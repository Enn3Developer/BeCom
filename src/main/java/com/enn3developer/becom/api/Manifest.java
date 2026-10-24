package com.enn3developer.becom.api;

import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import com.enn3developer.becom.logic.app.AppManifest;

/**
 * What a Java app says about itself (docs/app-api.md §3.2): a Lua manifest's fields, under its rules. There is no
 * {@code api} field: the Java API's version is its package's.
 *
 * <pre>
 * Manifest.builder("examplemod_notes", "Notes")
 *     .version("2.0")
 *     .about("A note kept on the phone, and a counter.")
 *     .accent(0x2a6aaa)
 *     .uses(Use.STORAGE, Use.NOTIFY, Use.NET)
 *     .icon("........", "..aaaa..", ".a....a.", ".a.ff.a.", ".a....a.", ".a.ff.a.", "..aaaa..", "........")
 *     .build();
 * </pre>
 */
public final class Manifest {

    private final String id, name, version, about, icon;
    private final int accent;
    private final Set<Use> uses;

    private Manifest(Builder b) {
        this.id = b.id;
        this.name = b.name;
        this.version = b.version;
        this.about = b.about;
        this.accent = b.accent;
        this.uses = Collections.unmodifiableSet(EnumSet.copyOf(b.uses));
        this.icon = b.icon;
    }

    public static Builder builder(String id, String name) {
        return new Builder(id, name);
    }

    public static final class Builder {

        private final String id, name;
        private String version = AppManifest.DEFAULT_VERSION;
        private String about = "";
        private int accent = AppManifest.DEFAULT_ACCENT;
        private final Set<Use> uses = EnumSet.noneOf(Use.class);
        private String icon = "";

        private Builder(String id, String name) {
            this.id = id;
            this.name = name;
        }

        public Builder version(String version) {
            this.version = version;
            return this;
        }

        public Builder about(String about) {
            this.about = about;
            return this;
        }

        /** A colour, 0x000000 to 0xffffff: the app bar and the icon's square. */
        public Builder accent(int accent) {
            this.accent = accent;
            return this;
        }

        public Builder uses(Use... uses) {
            for (Use use : uses) {
                if (use == null) throw new IllegalArgumentException("null isn't a use");
                this.uses.add(use);
            }
            return this;
        }

        /** 8 rows of 8: a palette digit a pixel, . for none. */
        public Builder icon(String... rows) {
            String why = AppManifest.badIcon(List.of(rows));
            if (why != null) throw new IllegalArgumentException(why);
            this.icon = AppManifest.icon(List.of(rows));
            return this;
        }

        /** @throws IllegalArgumentException for anything a Lua app's manifest would be refused for */
        public Manifest build() {
            if (id == null || name == null) throw new IllegalArgumentException("a manifest needs an id and a name");
            if (version == null || about == null) throw new IllegalArgumentException("version and about are text");
            for (String why : new String[] { AppManifest.badId(id), AppManifest.badName(name),
                AppManifest.badVersion(version), AppManifest.badAbout(about), AppManifest.badAccent(accent) }) {
                if (why != null) throw new IllegalArgumentException(why);
            }
            return new Manifest(this);
        }
    }

    public String id() {
        return id;
    }

    public String name() {
        return name;
    }

    public String version() {
        return version;
    }

    public String about() {
        return about;
    }

    public int accent() {
        return accent;
    }

    public Set<Use> uses() {
        return uses;
    }

    /** The icon's 8 rows run together, 64 characters; empty for none. */
    public String icon() {
        return icon;
    }

    @Override
    public String toString() {
        return "Manifest(" + id + ", " + name + " " + version + ")";
    }
}
