package com.enn3developer.becom.logic.app.java;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * The threads Java apps' rounds run on (docs/app-api.md §1.1, §10.3): a few, each taking the next round waiting. One
 * app's rounds never overlap, whatever phones they're for, so its code never races itself; two apps' may run at once.
 * Rounds come back to the thread that handed them in, timed by the clock it gives. One that runs too long is reported
 * hung, once: since a stuck thread can't be stopped safely, its worker is written off and another takes its place, up
 * to twice as many threads as asked for. A written-off worker ends when its round comes back, if it does.
 * <p>
 * Every method but the workers' own runs on one thread, the server's.
 *
 * @param <T> what the host tags a round with, to know it again when it comes back
 */
public final class JavaWorkers<T> {

    /**
     * A round that came back: whose, tagged as it was handed in, what it made or the throwable that escaped it, how
     * long it ran, and whether it was reported hung before it came back.
     */
    public record Done<T> (String app, T tag, JavaRound.Output output, Throwable error, long nanos, boolean late) {}

    /** A round that ran past the limit, reported once. */
    public record Hung<T> (String app, T tag) {}

    private final class Job {

        final String app;
        final T tag;
        final Supplier<JavaRound.Output> round;
        // Written by the worker that takes it; read by the server thread.
        volatile Worker worker;
        volatile long started;
        volatile boolean running;
        // The server thread's own.
        boolean reported;

        Job(String app, T tag, Supplier<JavaRound.Output> round) {
            this.app = app;
            this.tag = tag;
            this.round = round;
        }
    }

    private final class Result {

        final Job job;
        final JavaRound.Output output;
        final Throwable error;
        final long nanos;

        Result(Job job, JavaRound.Output output, Throwable error, long nanos) {
            this.job = job;
            this.output = output;
            this.error = error;
            this.nanos = nanos;
        }
    }

    private final class Worker extends Thread {

        volatile boolean writtenOff;

        Worker(String name) {
            super(name);
            setDaemon(true);
        }

        @Override
        public void run() {
            try {
                while (!stopped) {
                    Job job = queue.take();
                    job.worker = this;
                    job.started = clock.getAsLong();
                    job.running = true;
                    JavaRound.Output output = null;
                    Throwable error = null;
                    try {
                        output = job.round.get();
                    } catch (Throwable e) {
                        error = e;
                    }
                    Result result = new Result(job, output, error, clock.getAsLong() - job.started);
                    // Written off, it's gone before its round is back: whoever sees the round sees room for another.
                    boolean last = writtenOff;
                    if (last) leave();
                    done.add(result);
                    if (last) return;
                }
            } catch (InterruptedException e) {
                // Stopped.
            } finally {
                leave();
            }
        }

        private void leave() {
            synchronized (JavaWorkers.this) {
                workers.remove(this);
            }
        }
    }

    private final int threads;
    private final LongSupplier clock;
    private final String name;
    private final BlockingQueue<Job> queue = new LinkedBlockingQueue<>();
    private final BlockingQueue<Result> done = new LinkedBlockingQueue<>();
    // Each app's round, waiting or running, until it's collected.
    private final Map<String, Job> jobs = new HashMap<>();
    // Every worker whose thread is alive, written off or not; the workers' own exits change it too.
    private final List<Worker> workers = new ArrayList<>();
    private volatile boolean stopped;
    private int made;

    /**
     * {@code threads} workers, started when the first round comes, timing rounds by {@code clock}, in nanoseconds;
     * their threads are named after {@code name}.
     */
    public JavaWorkers(int threads, LongSupplier clock, String name) {
        if (threads < 1) throw new IllegalArgumentException("at least one thread, not " + threads);
        this.threads = threads;
        this.clock = clock;
        this.name = name;
    }

    /** Whether a round of {@code app} waits or runs. */
    public boolean busy(String app) {
        return jobs.containsKey(app);
    }

    /**
     * Hands in a round of {@code app}, tagged {@code tag}, to run on a worker.
     *
     * @throws IllegalStateException while one of its rounds waits or runs, or once the workers stopped
     */
    public void submit(String app, T tag, Supplier<JavaRound.Output> round) {
        if (stopped) throw new IllegalStateException("the workers stopped");
        if (jobs.containsKey(app)) throw new IllegalStateException("a round of " + app + " waits or runs already");
        Job job = new Job(app, tag, round);
        jobs.put(app, job);
        queue.add(job);
        topUp();
    }

    /** The rounds that came back since the last call, in the order they did. */
    public List<Done<T>> finished() {
        List<Done<T>> out = new ArrayList<>();
        for (Result r = done.poll(); r != null; r = done.poll()) out.add(collect(r));
        topUp();
        return out;
    }

    /**
     * The rounds that came back, once every round handed in did, or {@code wait} nanoseconds passed, by the real
     * time: for when the server stops.
     */
    public List<Done<T>> settle(long wait) throws InterruptedException {
        long deadline = System.nanoTime() + wait;
        List<Done<T>> out = new ArrayList<>(finished());
        while (!jobs.isEmpty()) {
            Result r = done.poll(deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
            if (r == null) break;
            out.add(collect(r));
        }
        topUp();
        return out;
    }

    private Done<T> collect(Result r) {
        jobs.remove(r.job.app);
        return new Done<>(r.job.app, r.job.tag, r.output, r.error, r.nanos, r.job.reported);
    }

    /**
     * The rounds running longer than {@code limit} nanoseconds, each reported once: their workers are written off, and
     * others take their places while there's room.
     */
    public List<Hung<T>> hung(long limit) {
        List<Hung<T>> out = new ArrayList<>();
        long now = clock.getAsLong();
        for (Job job : jobs.values()) {
            if (job.reported || !job.running || now - job.started <= limit) continue;
            job.reported = true;
            job.worker.writtenOff = true;
            out.add(new Hung<>(job.app, job.tag));
        }
        if (!out.isEmpty()) topUp();
        return out;
    }

    /** The workers whose threads are alive, written off or not. */
    public synchronized int alive() {
        return workers.size();
    }

    /** Stops the workers: what waits is dropped, and what runs comes back to nobody. */
    public synchronized void stop() {
        stopped = true;
        queue.clear();
        jobs.clear();
        for (Worker worker : workers) worker.interrupt();
    }

    // Starts workers until enough of them aren't written off, within the cap.
    private synchronized void topUp() {
        if (stopped) return;
        int live = 0;
        for (Worker worker : workers) if (!worker.writtenOff) live++;
        while (live < threads && workers.size() < 2 * threads) {
            Worker worker = new Worker(name + " #" + ++made);
            workers.add(worker);
            worker.start();
            live++;
        }
    }
}
