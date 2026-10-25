package com.enn3developer.becom.api;

import java.util.List;

/**
 * The codecs of what the system's queries answer (docs/app-api.md §6.2, §6.8), in the very shape the round's snapshot
 * and a Lua app have it: what reads them out of the snapshot, and what keeps one in an app's state, as a Lua app keeps
 * the table it got. Each record has its own as {@code CODEC}.
 * <p>
 * Each codec here uses only the ones above it: a record's {@code CODEC} is one of these, so using those here would
 * read them before they're made.
 */
final class Records {

    private Records() {}

    /** An int: an integer that fits in one. */
    static final Codec<Integer> INT = Codec.of(Value::of, v -> {
        long n = v.asLong();
        if (n < Integer.MIN_VALUE || n > Integer.MAX_VALUE) throw new Value.Mismatch(n + " is past an int");
        return (int) n;
    });

    /** Uses, by their words. */
    static final Codec<List<Use>> USES = Codec.of(
        uses -> Value.of(
            uses.stream()
                .map(Use::word)
                .toList()),
        words -> List.copyOf(Sys.uses(words)));

    /** {@code codec}'s, or nil for null: a field that's left out when there's nothing in it. */
    static <T> Codec<T> nullable(Codec<T> codec) {
        return new Codec<>() {

            @Override
            public Value encode(T value) {
                return value == null ? Value.NIL : codec.encode(value);
            }

            @Override
            public T decode(Value value) {
                return value.isNil() ? null : codec.decode(value);
            }
        };
    }

    // region The phone

    static final Codec<AppContext.Signal> SIGNAL = Codec.object(
        AppContext.Signal::new,
        Codec.field("level", INT, AppContext.Signal::level),
        Codec.field("name", Codec.STRING, AppContext.Signal::name));

    static final Codec<AppContext.Losses> LOSSES = Codec.object(
        AppContext.Losses::new,
        Codec.field("distance", Codec.DOUBLE, AppContext.Losses::distance),
        Codec.field("terrain", Codec.DOUBLE, AppContext.Losses::terrain),
        Codec.field("cover", Codec.DOUBLE, AppContext.Losses::cover),
        Codec.field("weather", Codec.DOUBLE, AppContext.Losses::weather),
        Codec.field("noise", Codec.DOUBLE, AppContext.Losses::noise));

    static final Codec<AppContext.Radio> RADIO;

    static {
        var served = Codec.field("served", Codec.BOOL, AppContext.Radio::served);
        var sky = Codec.field("sky", Codec.BOOL, AppContext.Radio::sky);
        var tier = Codec.field("tier", INT, AppContext.Radio::tier);
        var budget = Codec.field("budget", Codec.DOUBLE, AppContext.Radio::budget);
        var snr = Codec.field("snr", Codec.DOUBLE, AppContext.Radio::snr);
        var level = Codec.field("level", INT, AppContext.Radio::level);
        var name = Codec.field("name", Codec.STRING, AppContext.Radio::name);
        var losses = Codec.field("losses", LOSSES, AppContext.Radio::losses);
        var via = Codec.field("via", Codec.STRING, AppContext.Radio::via);
        var viaTier = Codec.field("via_tier", INT, AppContext.Radio::viaTier);
        var network = Codec.field("network", Codec.STRING, AppContext.Radio::network);
        var inRange = Codec.field("in_range", Codec.BOOL, AppContext.Radio::inRange);
        RADIO = ObjectCodec.of(
            t -> new AppContext.Radio(
                served.read(t),
                sky.read(t),
                tier.read(t),
                budget.read(t),
                snr.read(t),
                level.read(t),
                name.read(t),
                losses.read(t),
                via.read(t),
                viaTier.read(t),
                network.read(t),
                inRange.read(t)),
            served,
            sky,
            tier,
            budget,
            snr,
            level,
            name,
            losses,
            via,
            viaTier,
            network,
            inRange);
    }

    // endregion

    // region Contacts, history and the call

    static final Codec<AppContext.Contact> CONTACT = Codec.object(
        AppContext.Contact::new,
        Codec.field("number", INT, AppContext.Contact::number),
        Codec.field("name", Codec.STRING, AppContext.Contact::name),
        Codec.field("kind", Codec.STRING, AppContext.Contact::kind));

    static final Codec<AppContext.CallRecord> CALL_RECORD = Codec.object(
        AppContext.CallRecord::new,
        Codec.field("time", Codec.LONG, AppContext.CallRecord::time),
        Codec.field("number", INT, AppContext.CallRecord::number),
        Codec.field("name", Codec.STRING, AppContext.CallRecord::name),
        Codec.field("direction", Codec.STRING, AppContext.CallRecord::direction),
        Codec.field("unseen", Codec.BOOL, AppContext.CallRecord::unseen),
        Codec.field("player", nullable(Codec.STRING), AppContext.CallRecord::player));

    static final Codec<AppContext.Party> PARTY = Codec.object(
        AppContext.Party::new,
        Codec.field("number", INT, AppContext.Party::number),
        Codec.field("name", Codec.STRING, AppContext.Party::name));

    static final Codec<AppContext.Member> MEMBER = Codec.object(
        AppContext.Member::new,
        Codec.field("number", INT, AppContext.Member::number),
        Codec.field("name", Codec.STRING, AppContext.Member::name),
        Codec.field("level", INT, AppContext.Member::level),
        Codec.field("ringing", Codec.BOOL, AppContext.Member::ringing));

    static final Codec<AppContext.Video> VIDEO = Codec.object(
        AppContext.Video::new,
        Codec.field("capable", Codec.BOOL, AppContext.Video::capable),
        Codec.field("call", Codec.BOOL, AppContext.Video::call),
        Codec.field("front", Codec.BOOL, AppContext.Video::front),
        Codec.field("rear", Codec.BOOL, AppContext.Video::rear),
        Codec.field("rear_possible", Codec.BOOL, AppContext.Video::rearPossible),
        Codec.field("active", Codec.BOOL, AppContext.Video::active));

    static final Codec<AppContext.CurrentCall> CURRENT_CALL = Codec.object(
        AppContext.CurrentCall::new,
        Codec.field("state", Codec.STRING, AppContext.CurrentCall::state),
        Codec.field("other", nullable(PARTY), AppContext.CurrentCall::other),
        Codec.field("members", Codec.list(MEMBER), AppContext.CurrentCall::members),
        Codec.field("video", VIDEO, AppContext.CurrentCall::video));

    // endregion

    // region Settings and apps

    static final Codec<AppContext.PhoneSettings> PHONE_SETTINGS;

    static {
        var on = Codec.field("on", Codec.BOOL, AppContext.PhoneSettings::on);
        var silent = Codec.field("silent", Codec.BOOL, AppContext.PhoneSettings::silent);
        var dnd = Codec.field("dnd", Codec.BOOL, AppContext.PhoneSettings::dnd);
        var hidden = Codec.field("hidden", Codec.BOOL, AppContext.PhoneSettings::hidden);
        var saver = Codec.field("saver", Codec.BOOL, AppContext.PhoneSettings::saver);
        var warns = Codec.field("warns", Codec.BOOL, AppContext.PhoneSettings::warns);
        var cameraKey = Codec.field("camera_key", Codec.BOOL, AppContext.PhoneSettings::cameraKey);
        var videoCorner = Codec.field("video_corner", Codec.STRING, AppContext.PhoneSettings::videoCorner);
        var callApp = Codec.field("call_app", Codec.STRING, AppContext.PhoneSettings::callApp);
        PHONE_SETTINGS = ObjectCodec.of(
            t -> new AppContext.PhoneSettings(
                on.read(t),
                silent.read(t),
                dnd.read(t),
                hidden.read(t),
                saver.read(t),
                warns.read(t),
                cameraKey.read(t),
                videoCorner.read(t),
                callApp.read(t)),
            on,
            silent,
            dnd,
            hidden,
            saver,
            warns,
            cameraKey,
            videoCorner,
            callApp);
    }

    static final Codec<AppContext.Blocked> BLOCKED = Codec.object(
        AppContext.Blocked::new,
        Codec.field("player", Codec.STRING, AppContext.Blocked::player),
        Codec.field("name", Codec.STRING, AppContext.Blocked::name));

    static final Codec<AppContext.AppInfo> APP_INFO;

    static {
        var id = Codec.field("id", Codec.STRING, AppContext.AppInfo::id);
        var name = Codec.field("name", Codec.STRING, AppContext.AppInfo::name);
        var version = Codec.field("version", Codec.STRING, AppContext.AppInfo::version);
        var author = Codec.field("author", Codec.STRING, AppContext.AppInfo::author);
        var about = Codec.field("about", Codec.STRING, AppContext.AppInfo::about);
        var accent = Codec.field("accent", INT, AppContext.AppInfo::accent);
        var icon = Codec.field("icon", nullable(Codec.STRING), AppContext.AppInfo::icon);
        var runtime = Codec.field("runtime", Codec.STRING, AppContext.AppInfo::runtime);
        var origin = Codec.field("origin", Codec.STRING, AppContext.AppInfo::origin);
        var where = Codec.field("where", Codec.STRING, AppContext.AppInfo::where);
        var uses = Codec.field("uses", USES, AppContext.AppInfo::uses);
        var allowed = Codec.field("allowed", USES, AppContext.AppInfo::allowed);
        var background = Codec.field("background", Codec.BOOL, AppContext.AppInfo::background);
        var missing = Codec.field("missing", Codec.BOOL, AppContext.AppInfo::missing);
        var slow = Codec.field("slow", Codec.BOOL, AppContext.AppInfo::slow);
        var woke = Codec.field("woke", INT, AppContext.AppInfo::woke);
        var eu = Codec.field("eu", Codec.LONG, AppContext.AppInfo::eu);
        var size = Codec.field("size", Codec.LONG, AppContext.AppInfo::size);
        var files = Codec.field("files", Codec.LONG, AppContext.AppInfo::files);
        var room = Codec.field("room", Codec.LONG, AppContext.AppInfo::room);
        APP_INFO = ObjectCodec.of(
            t -> new AppContext.AppInfo(
                id.read(t),
                name.read(t),
                version.read(t),
                author.read(t),
                about.read(t),
                accent.read(t),
                icon.read(t),
                runtime.read(t),
                origin.read(t),
                where.read(t),
                uses.read(t),
                allowed.read(t),
                background.read(t),
                missing.read(t),
                slow.read(t),
                woke.read(t),
                eu.read(t),
                size.read(t),
                files.read(t),
                room.read(t)),
            id,
            name,
            version,
            author,
            about,
            accent,
            icon,
            runtime,
            origin,
            where,
            uses,
            allowed,
            background,
            missing,
            slow,
            woke,
            eu,
            size,
            files,
            room);
    }

    static final Codec<AppContext.LogLine> LOG_LINE = Codec.object(
        AppContext.LogLine::new,
        Codec.field("time", Codec.LONG, AppContext.LogLine::time),
        Codec.field("level", Codec.STRING, AppContext.LogLine::level),
        Codec.field("text", Codec.STRING, AppContext.LogLine::text));

    static final Codec<AppContext.Share> SHARE = Codec.object(
        AppContext.Share::new,
        Codec.field("name", Codec.STRING, AppContext.Share::name),
        Codec.field("share", INT, AppContext.Share::share));

    static final Codec<AppContext.Battery> BATTERY;

    static {
        var charge = Codec.field("charge", Codec.LONG, AppContext.Battery::charge);
        var max = Codec.field("max", Codec.LONG, AppContext.Battery::max);
        var standby = Codec.field("standby", Codec.LONG, AppContext.Battery::standby);
        var call = Codec.field("call", Codec.LONG, AppContext.Battery::call);
        var charging = Codec.field("charging", Codec.BOOL, AppContext.Battery::charging);
        var saving = Codec.field("saving", Codec.BOOL, AppContext.Battery::saving);
        var uses = Codec.field("uses", Codec.list(SHARE), AppContext.Battery::uses);
        var apps = Codec.field("apps", Codec.list(SHARE), AppContext.Battery::apps);
        BATTERY = ObjectCodec.of(
            t -> new AppContext.Battery(
                charge.read(t),
                max.read(t),
                standby.read(t),
                call.read(t),
                charging.read(t),
                saving.read(t),
                uses.read(t),
                apps.read(t)),
            charge,
            max,
            standby,
            call,
            charging,
            saving,
            uses,
            apps);
    }

    // endregion

    // region me

    static final Codec<AppContext.Me.Entry> ME_ENTRY;

    static {
        var key = Codec.field("key", Codec.STRING, AppContext.Me.Entry::key);
        var kind = Codec.field("kind", Codec.STRING, AppContext.Me.Entry::kind);
        var id = Codec.field("id", Codec.STRING, AppContext.Me.Entry::id);
        var meta = Codec.field("meta", INT, AppContext.Me.Entry::meta);
        var name = Codec.field("name", Codec.STRING, AppContext.Me.Entry::name);
        var amount = Codec.field("amount", Codec.LONG, AppContext.Me.Entry::amount);
        var craftable = Codec.field("craftable", Codec.BOOL, AppContext.Me.Entry::craftable);
        ME_ENTRY = ObjectCodec.of(
            t -> new AppContext.Me.Entry(
                key.read(t),
                kind.read(t),
                id.read(t),
                meta.read(t),
                name.read(t),
                amount.read(t),
                craftable.read(t)),
            key,
            kind,
            id,
            meta,
            name,
            amount,
            craftable);
    }

    static final Codec<AppContext.Me.Amount> ME_AMOUNT = Codec.object(
        AppContext.Me.Amount::new,
        Codec.field("entry", ME_ENTRY, AppContext.Me.Amount::entry),
        Codec.field("amount", Codec.LONG, AppContext.Me.Amount::amount));

    static final Codec<AppContext.Me.Plan> ME_PLAN = Codec.object(
        AppContext.Me.Plan::new,
        Codec.field("id", Codec.STRING, AppContext.Me.Plan::id),
        Codec.field("target", ME_ENTRY, AppContext.Me.Plan::target),
        Codec.field("amount", Codec.LONG, AppContext.Me.Plan::amount),
        Codec.field("bytes", Codec.LONG, AppContext.Me.Plan::bytes),
        Codec.field("missing", Codec.list(ME_AMOUNT), AppContext.Me.Plan::missing),
        Codec.field("uses", Codec.list(ME_AMOUNT), AppContext.Me.Plan::uses));

    static final Codec<AppContext.Me.Job> ME_JOB = Codec.object(
        AppContext.Me.Job::new,
        Codec.field("job", Codec.STRING, AppContext.Me.Job::job),
        Codec.field("target", ME_ENTRY, AppContext.Me.Job::target),
        Codec.field("amount", Codec.LONG, AppContext.Me.Job::amount),
        Codec.field("progress", Codec.DOUBLE, AppContext.Me.Job::progress));

    static final Codec<AppContext.Me.Power> ME_POWER = Codec.object(
        AppContext.Me.Power::new,
        Codec.field("stored", Codec.DOUBLE, AppContext.Me.Power::stored),
        Codec.field("max", Codec.DOUBLE, AppContext.Me.Power::max),
        Codec.field("usage", Codec.DOUBLE, AppContext.Me.Power::usage));

    static final Codec<AppContext.Me.Cells> ME_CELLS = Codec.object(
        AppContext.Me.Cells::new,
        Codec.field("bytes_used", Codec.LONG, AppContext.Me.Cells::bytesUsed),
        Codec.field("bytes_total", Codec.LONG, AppContext.Me.Cells::bytesTotal),
        Codec.field("types_used", Codec.LONG, AppContext.Me.Cells::typesUsed),
        Codec.field("types_total", Codec.LONG, AppContext.Me.Cells::typesTotal));

    static final Codec<AppContext.Me.Storage> ME_STORAGE = Codec.object(
        AppContext.Me.Storage::new,
        Codec.field("items", ME_CELLS, AppContext.Me.Storage::items),
        Codec.field("fluids", ME_CELLS, AppContext.Me.Storage::fluids));

    static final Codec<AppContext.Me.Cpu> ME_CPU = Codec.object(
        AppContext.Me.Cpu::new,
        Codec.field("name", Codec.STRING, AppContext.Me.Cpu::name),
        Codec.field("busy", Codec.BOOL, AppContext.Me.Cpu::busy),
        Codec.field("bytes", Codec.LONG, AppContext.Me.Cpu::bytes),
        Codec.field("co_processors", INT, AppContext.Me.Cpu::coProcessors));

    // endregion

    // region The store

    static final Codec<Sys.StorePage.StoreApp> STORE_APP;

    static {
        var id = Codec.field("id", Codec.STRING, Sys.StorePage.StoreApp::id);
        var name = Codec.field("name", Codec.STRING, Sys.StorePage.StoreApp::name);
        var version = Codec.field("version", Codec.STRING, Sys.StorePage.StoreApp::version);
        var author = Codec.field("author", Codec.STRING, Sys.StorePage.StoreApp::author);
        var about = Codec.field("about", Codec.STRING, Sys.StorePage.StoreApp::about);
        var installs = Codec.field("installs", Codec.LONG, Sys.StorePage.StoreApp::installs);
        var size = Codec.field("size", Codec.LONG, Sys.StorePage.StoreApp::size);
        var installed = Codec.field("installed", Codec.STRING, Sys.StorePage.StoreApp::installed);
        var icon = Codec.field("icon", nullable(Codec.STRING), Sys.StorePage.StoreApp::icon);
        var accent = Codec.field("accent", INT, Sys.StorePage.StoreApp::accent);
        var uses = Codec.field("uses", USES, Sys.StorePage.StoreApp::uses);
        var days = Codec.field("days", INT, Sys.StorePage.StoreApp::days);
        var team = Codec.field("team", Codec.BOOL, Sys.StorePage.StoreApp::team);
        var reported = Codec.field("reported", Codec.BOOL, Sys.StorePage.StoreApp::reported);
        var mod = Codec.field("mod", Codec.BOOL, Sys.StorePage.StoreApp::mod);
        STORE_APP = ObjectCodec.of(
            t -> new Sys.StorePage.StoreApp(
                id.read(t),
                name.read(t),
                version.read(t),
                author.read(t),
                about.read(t),
                installs.read(t),
                size.read(t),
                installed.read(t),
                icon.read(t),
                accent.read(t),
                uses.read(t),
                days.read(t),
                team.read(t),
                reported.read(t),
                mod.read(t)),
            id,
            name,
            version,
            author,
            about,
            installs,
            size,
            installed,
            icon,
            accent,
            uses,
            days,
            team,
            reported,
            mod);
    }

    // endregion
}
