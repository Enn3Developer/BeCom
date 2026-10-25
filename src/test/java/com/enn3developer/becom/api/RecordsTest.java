package com.enn3developer.becom.api;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

/** The query results' codecs (docs/app-api.md §6.8): what keeps them in an app's state, and reads the snapshot. */
class RecordsTest {

    @Test
    void the_wide_records_read_back_what_they_wrote_field_for_field() {
        // Every field differs from its neighbours of the same type, so one read into another's place shows.
        AppContext.Radio radio = new AppContext.Radio(
            true,
            false,
            2,
            110.0,
            34.5,
            3,
            "high",
            new AppContext.Losses(1, 2, 3, 4, 5),
            "antenna",
            4,
            "Base",
            true);
        AppContext.PhoneSettings settings = new AppContext.PhoneSettings(
            true,
            false,
            true,
            false,
            true,
            false,
            true,
            "bottom_left",
            "becom_dialer");
        AppContext.AppInfo app = new AppContext.AppInfo(
            "notes",
            "Notes",
            "1.2",
            "Alice",
            "Keeps notes.",
            0x2f5f9f,
            "ff",
            "lua",
            "computer",
            "1, 2, 3",
            List.of(Use.NET, Use.NOTIFY),
            List.of(Use.NET),
            true,
            false,
            true,
            7,
            800,
            4096,
            512,
            65536);
        AppContext.Battery battery = new AppContext.Battery(
            700,
            1000,
            95,
            41,
            true,
            false,
            List.of(new AppContext.Share("calls", 60)),
            List.of(new AppContext.Share("Notes", 10)));
        Sys.StorePage.StoreApp store = new Sys.StorePage.StoreApp(
            "chat",
            "Chat",
            "2.0",
            "Bob",
            "Talks.",
            12,
            3000,
            "1.0",
            "0f",
            0x9f2f5a,
            List.of(Use.NET),
            5,
            true,
            false,
            true);

        assertEquals(radio, AppContext.Radio.CODEC.decode(AppContext.Radio.CODEC.encode(radio)), "Radio");
        assertEquals(
            settings,
            AppContext.PhoneSettings.CODEC.decode(AppContext.PhoneSettings.CODEC.encode(settings)),
            "PhoneSettings");
        assertEquals(app, AppContext.AppInfo.CODEC.decode(AppContext.AppInfo.CODEC.encode(app)), "AppInfo");
        assertEquals(battery, AppContext.Battery.CODEC.decode(AppContext.Battery.CODEC.encode(battery)), "Battery");
        assertEquals(
            store,
            Sys.StorePage.StoreApp.CODEC.decode(Sys.StorePage.StoreApp.CODEC.encode(store)),
            "StoreApp");
    }

    @Test
    void the_settings_read_the_names_a_lua_app_has_them_by() {
        Value snapshot = Value.table(
            "on",
            true,
            "silent",
            false,
            "dnd",
            false,
            "hidden",
            false,
            "saver",
            false,
            "warns",
            true,
            "camera_key",
            true,
            "video_corner",
            "top_left",
            "call_app",
            "becom_dialer");

        assertEquals(
            new AppContext.PhoneSettings(true, false, false, false, false, true, true, "top_left", "becom_dialer"),
            AppContext.PhoneSettings.CODEC.decode(snapshot));
    }
}
