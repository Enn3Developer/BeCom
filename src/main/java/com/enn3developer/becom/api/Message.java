package com.enn3developer.becom.api;

/** A message a handler got (docs/app-api.md §4.5), with what its {@link Msg} says it carries. */
public interface Message<T> {

    /** Its dotted name: {@code "notes.add"}. */
    String type();

    /** What it carries; null for a {@code Msg<Void>}. */
    T data();

    /** Who sent it, for a message in {@code inbox.phone} or {@code inbox.remote}; null for the app's own. */
    Address from();
}
