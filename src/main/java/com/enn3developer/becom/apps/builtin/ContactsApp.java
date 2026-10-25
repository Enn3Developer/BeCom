package com.enn3developer.becom.apps.builtin;

import java.util.ArrayList;
import java.util.List;

import com.enn3developer.becom.api.AppContext;
import com.enn3developer.becom.api.Codec;
import com.enn3developer.becom.api.Glyph;
import com.enn3developer.becom.api.Handlers;
import com.enn3developer.becom.api.Key;
import com.enn3developer.becom.api.Manifest;
import com.enn3developer.becom.api.Msg;
import com.enn3developer.becom.api.Page;
import com.enn3developer.becom.api.PhoneApp;
import com.enn3developer.becom.api.State;
import com.enn3developer.becom.api.Sys;
import com.enn3developer.becom.api.Tone;
import com.enn3developer.becom.api.Ui;
import com.enn3developer.becom.api.Use;

/**
 * Contacts (docs/app-api.md §9.1): the phones in reach, as its holder may call them, five to a page, each one to call,
 * by video when it has a screen, or to block its owner. Only the phone's owner and their team block anyone.
 */
final class ContactsApp implements PhoneApp {

    static final String ID = "becom_contacts";

    private static final Key<List<AppContext.Contact>> CONTACTS = Key
        .of("contacts", Codec.list(AppContext.Contact.CODEC), List.of());
    // Whether its holder may block: the phone's owner, or their team.
    private static final Key<Boolean> MANAGES = Key.of("manages", Codec.BOOL, false);

    private static final Msg<Long> DIAL = Msg.on(ID, "dial", Codec.LONG);
    private static final Msg<Long> VIDEO = Msg.on(ID, "video", Codec.LONG);
    private static final Msg<Long> BLOCK = Msg.on(ID, "block", Codec.LONG);

    @Override
    public Manifest manifest() {
        return Manifest.builder(ID, "Contacts")
            .about("The phones in reach, to call.")
            .accent(0x2f5f9f)
            .uses(Use.CONTACTS, Use.CALLS, Use.SETTINGS)
            .icon("........", "...ff...", "...ff...", "........", "..ffff..", ".ffffff.", ".ffffff.", "........")
            .build();
    }

    @Override
    public void handlers(Handlers h) {
        h.handle(Sys.APP_OPEN, (ctx, state, msg) -> read(ctx, state));
        h.handle(Sys.CONTACTS_CHANGED, (ctx, state, msg) -> read(ctx, state));
        h.handle(
            DIAL,
            (ctx, state, msg) -> ctx.calls()
                .dial((int) (long) msg.data(), false));
        h.handle(
            VIDEO,
            (ctx, state, msg) -> ctx.calls()
                .dial((int) (long) msg.data(), true));
        h.handle(
            BLOCK,
            (ctx, state, msg) -> ctx.settings()
                .block((int) (long) msg.data()));
    }

    private static void read(AppContext ctx, State state) {
        state.write()
            .set(
                CONTACTS,
                ctx.contacts()
                    .list()
                    .orElse(List.of()))
            .set(
                MANAGES,
                ctx.settings()
                    .blocked()
                    .isOk());
    }

    @Override
    public Page view(State state) {
        List<AppContext.Contact> contacts = state.get(CONTACTS);
        if (contacts.isEmpty()) return Ui.page(
            "Contacts",
            Ui.text("Nobody else has a phone yet.")
                .tone(Tone.DIM));
        boolean manages = state.get(MANAGES);
        List<Ui.Widget<?>> rows = new ArrayList<>();
        for (AppContext.Contact contact : contacts) {
            long number = contact.number();
            boolean telephone = "telephone".equals(contact.kind());
            List<Ui.MenuItem> menu = new ArrayList<>();
            menu.add(Ui.menuItem("Call " + contact.name(), DIAL, number));
            // A Telephone has no screen to see anyone on.
            if (!telephone) menu.add(Ui.menuItem("Video call", VIDEO, number));
            if (manages) menu.add(
                Ui.menuItem("Block", BLOCK, number)
                    .tone(Tone.BAD));
            Ui.Entry row = Ui.entry(contact.name())
                .key(String.valueOf(number))
                .sub(Words.number(contact.number()) + (telephone ? ", Telephone" : ""))
                .action(Glyph.PHONE, DIAL, number)
                .menu(menu.toArray(new Ui.MenuItem[0]));
            if (telephone) row.chip("TEL");
            else if (Words.player(contact.name())) row.player(contact.name());
            else row.glyph(Glyph.PHONE);
            rows.add(row);
        }
        return Ui.page(
            "Contacts",
            Ui.list(rows)
                .rows(5)
                .paged(true));
    }
}
