package com.enn3developer.becom.api;

/**
 * Where an app says which messages it handles (docs/app-api.md §4), once, at registration. A message's tree is part of
 * its declaration, so there's one call for all three trees.
 */
public interface Handlers {

    /**
     * Handles {@code msg} with {@code handler}.
     *
     * @throws IllegalArgumentException for a message handled twice, or an inbox message that's another app's
     */
    <T> void handle(Msg<T> msg, Handler<T> handler);
}
