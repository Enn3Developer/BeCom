package com.enn3developer.becom.logic.app.java;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * The workers Java apps' rounds run on (docs/app-api.md §1.1, §10.3): one round of an app at a time, two apps' at
 * once, and a round stuck past the limit reported hung, its worker written off and replaced up to a cap.
 */
class JavaWorkersTest {

    private static final JavaRound.Output OUT = new JavaRound.Output(Map.of(), null, false, false, 1);
    private static final long SECOND = TimeUnit.SECONDS.toNanos(1);
    // Bounds every wait, so a broken pool fails the test instead of hanging it.
    private static final long PATIENCE = 5 * SECOND;

    // The clock the workers time rounds by, which only the test moves.
    private final AtomicLong now = new AtomicLong();
    private final List<JavaWorkers<String>> made = new ArrayList<>();
    private final List<CountDownLatch> holds = new ArrayList<>();

    @AfterEach
    void stop() {
        for (CountDownLatch hold : holds) hold.countDown();
        for (JavaWorkers<String> workers : made) workers.stop();
    }

    private JavaWorkers<String> workers(int threads) {
        JavaWorkers<String> workers = new JavaWorkers<>(threads, now::get, "test worker");
        made.add(workers);
        return workers;
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(PATIENCE, TimeUnit.NANOSECONDS)) throw new AssertionError("waited too long");
        } catch (InterruptedException e) {
            throw new AssertionError(e);
        }
    }

    /** A round that says it started, then runs until {@code hold} is let go. */
    private Supplier<JavaRound.Output> held(CountDownLatch started, CountDownLatch hold) {
        holds.add(hold);
        return () -> {
            started.countDown();
            await(hold);
            return OUT;
        };
    }

    @Test
    void a_round_comes_back_with_its_app_its_tag_and_what_it_made() throws Exception {
        JavaWorkers<String> workers = workers(1);

        workers.submit("notes", "phone 1234", () -> OUT);
        JavaWorkers.Done<String> done = workers.settle(PATIENCE)
            .get(0);

        assertEquals(List.of("notes", "phone 1234", OUT), List.of(done.app(), done.tag(), done.output()));
    }

    @Test
    void an_app_is_busy_from_its_rounds_handing_in_until_it_comes_back() throws Exception {
        JavaWorkers<String> workers = workers(1);
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch hold = new CountDownLatch(1);
        workers.submit("notes", "", held(started, hold));
        await(started);
        boolean running = workers.busy("notes");

        hold.countDown();
        workers.settle(PATIENCE);

        assertEquals(List.of(true, false), List.of(running, workers.busy("notes")));
    }

    @Test
    void a_second_round_of_an_app_whose_round_runs_is_refused() {
        JavaWorkers<String> workers = workers(2);
        workers.submit("notes", "", held(new CountDownLatch(1), new CountDownLatch(1)));

        assertThrows(IllegalStateException.class, () -> workers.submit("notes", "", () -> OUT));
    }

    @Test
    void two_apps_rounds_run_at_once() throws Exception {
        JavaWorkers<String> workers = workers(2);
        // Each round goes on only once both have started.
        CountDownLatch both = new CountDownLatch(2);
        Supplier<JavaRound.Output> meet = () -> {
            both.countDown();
            await(both);
            return OUT;
        };

        workers.submit("notes", "", meet);
        workers.submit("chat", "", meet);
        List<JavaWorkers.Done<String>> done = workers.settle(PATIENCE);

        assertEquals(
            List.of(OUT, OUT),
            done.stream()
                .map(JavaWorkers.Done::output)
                .toList());
    }

    @Test
    void what_escapes_a_round_comes_back_as_its_error() throws Exception {
        JavaWorkers<String> workers = workers(1);

        workers.submit("notes", "", () -> { throw new IllegalStateException("boom"); });
        Throwable error = workers.settle(PATIENCE)
            .get(0)
            .error();

        assertEquals("boom", error.getMessage());
    }

    @Test
    void a_round_is_timed_by_the_clock_it_was_given() throws Exception {
        JavaWorkers<String> workers = workers(1);
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch hold = new CountDownLatch(1);
        workers.submit("notes", "", held(started, hold));
        await(started);

        now.set(3 * SECOND);
        hold.countDown();

        assertEquals(
            3 * SECOND,
            workers.settle(PATIENCE)
                .get(0)
                .nanos());
    }

    @Test
    void a_round_running_past_the_limit_is_reported_hung() {
        JavaWorkers<String> workers = workers(1);
        CountDownLatch started = new CountDownLatch(1);
        workers.submit("notes", "phone 1234", held(started, new CountDownLatch(1)));
        await(started);

        now.set(10 * SECOND + 1);

        assertEquals(List.of(new JavaWorkers.Hung<>("notes", "phone 1234")), workers.hung(10 * SECOND));
    }

    @Test
    void a_round_running_just_the_limit_isnt_hung() {
        JavaWorkers<String> workers = workers(1);
        CountDownLatch started = new CountDownLatch(1);
        workers.submit("notes", "", held(started, new CountDownLatch(1)));
        await(started);

        now.set(10 * SECOND);

        assertEquals(List.of(), workers.hung(10 * SECOND));
    }

    @Test
    void a_hung_round_is_reported_once() {
        JavaWorkers<String> workers = workers(1);
        CountDownLatch started = new CountDownLatch(1);
        workers.submit("notes", "", held(started, new CountDownLatch(1)));
        await(started);
        now.set(11 * SECOND);
        workers.hung(10 * SECOND);

        now.set(30 * SECOND);

        assertEquals(List.of(), workers.hung(10 * SECOND));
    }

    @Test
    void a_round_is_timed_from_when_a_worker_takes_it_not_while_it_waits() {
        JavaWorkers<String> workers = workers(1);
        CountDownLatch started = new CountDownLatch(1);
        workers.submit("notes", "", held(started, new CountDownLatch(1)));
        await(started);
        workers.submit("chat", "", held(new CountDownLatch(1), new CountDownLatch(1)));

        now.set(11 * SECOND);

        assertEquals(List.of(new JavaWorkers.Hung<>("notes", "")), workers.hung(10 * SECOND));
    }

    @Test
    void another_worker_takes_a_hung_ones_place_so_other_apps_still_run() throws Exception {
        JavaWorkers<String> workers = workers(1);
        CountDownLatch started = new CountDownLatch(1);
        workers.submit("notes", "", held(started, new CountDownLatch(1)));
        await(started);
        now.set(11 * SECOND);
        workers.hung(10 * SECOND);

        CountDownLatch chatRan = new CountDownLatch(1);

        workers.submit("chat", "", () -> {
            chatRan.countDown();
            return OUT;
        });

        assertTrue(chatRan.await(PATIENCE, TimeUnit.NANOSECONDS));
    }

    @Test
    void a_hung_round_that_comes_back_comes_back_late() throws Exception {
        JavaWorkers<String> workers = workers(1);
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch hold = new CountDownLatch(1);
        workers.submit("notes", "", held(started, hold));
        await(started);
        now.set(11 * SECOND);
        workers.hung(10 * SECOND);

        hold.countDown();

        assertTrue(
            workers.settle(PATIENCE)
                .get(0)
                .late());
    }

    @Test
    void no_more_than_twice_the_threads_live_while_rounds_hang() {
        JavaWorkers<String> workers = workers(1);
        CountDownLatch notesStarted = new CountDownLatch(1);
        workers.submit("notes", "", held(notesStarted, new CountDownLatch(1)));
        await(notesStarted);
        now.set(11 * SECOND);
        workers.hung(10 * SECOND);
        CountDownLatch chatStarted = new CountDownLatch(1);
        workers.submit("chat", "", held(chatStarted, new CountDownLatch(1)));
        await(chatStarted);

        now.set(22 * SECOND);
        workers.hung(10 * SECOND);

        assertEquals(2, workers.alive());
    }

    @Test
    void a_written_off_worker_ends_once_its_round_comes_back() throws Exception {
        JavaWorkers<String> workers = workers(1);
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch hold = new CountDownLatch(1);
        workers.submit("notes", "", held(started, hold));
        await(started);
        now.set(11 * SECOND);
        workers.hung(10 * SECOND);
        int whileHung = workers.alive();

        hold.countDown();
        workers.settle(PATIENCE);

        assertEquals(List.of(2, 1), List.of(whileHung, workers.alive()));
    }

    @Test
    void stopped_workers_take_no_rounds() {
        JavaWorkers<String> workers = workers(1);
        workers.stop();

        assertThrows(IllegalStateException.class, () -> workers.submit("notes", "", () -> OUT));
    }
}
