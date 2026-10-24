package com.enn3developer.becom.apps;

import java.util.Map;

import li.cil.oc.api.Network;
import li.cil.oc.api.machine.Arguments;
import li.cil.oc.api.machine.Callback;
import li.cil.oc.api.machine.Context;
import li.cil.oc.api.network.Visibility;
import li.cil.oc.api.prefab.ManagedEnvironment;

/**
 * The {@code becom} component inside a phone (docs/app-api.md §10.1): what BeCom OS calls to run its apps' rounds.
 * Every call costs a server tick, since none is direct and BeCom's state lives on the server thread, so the OS makes
 * one per round, and the two others only as it boots and loads an app. Apps never call it: the OS does, for them.
 * <p>
 * Public because OC calls callbacks by reflection: on a package-private class every call quietly returns nothing.
 */
public final class PhoneComponent extends ManagedEnvironment {

    private final PhoneMachine host;
    private final AppHost apps;

    PhoneComponent(PhoneMachine host, AppHost apps) {
        this.host = host;
        this.apps = apps;
        setNode(
            Network.newNode(this, Visibility.Neighbors)
                .withComponent("becom")
                .create());
    }

    @Callback(
        doc = "function():string -- BeCom OS booted and takes rounds; returns the widget schema and the system's messages, encoded.")
    public Object[] ready(Context context, Arguments args) {
        return new Object[] { apps.ready(host) };
    }

    @Callback(
        doc = "function(outbox:string):string -- A round: what the apps did, encoded; returns what waits for them.")
    public Object[] round(Context context, Arguments args) {
        return new Object[] { apps.round(host.number, args.checkByteArray(0)) };
    }

    @Callback(doc = "function(id:string):table|nil -- An installed app's files by path.")
    public Object[] source(Context context, Arguments args) {
        Map<String, String> files = apps.source(host.number, args.checkString(0));
        return new Object[] { files };
    }
}
