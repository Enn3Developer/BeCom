package com.enn3developer.becom.client;

import java.util.function.Consumer;

import com.enn3developer.becom.client.audio.LineProfile;
import com.enn3developer.becom.client.audio.LineStage;
import com.enn3developer.becom.logic.SignalLevel;
import com.enn3developer.becom.voice.CallGroup;
import com.enn3developer.becom.voice.RadioGroup;
import com.enn3developer.gtnhvoice.api.client.GtnhVoiceClient;
import com.enn3developer.gtnhvoice.api.client.IPcmChain;
import com.enn3developer.gtnhvoice.api.client.IPlaybackFrame;
import com.enn3developer.gtnhvoice.api.client.IVoiceAddon;

/**
 * How BeCom audio sounds on the listener's client: one playback chain with a branch per level
 * and kind of group, picking frames by the group that routed them and the level the server said this player hears
 * that source at, each through a line of its {@link LineProfile}. Max is left clean, and radios stop at Medium. Last,
 * frames from a walkie or loudspeaker fade with distance, hiss and all.
 */
public final class ClientAudio {

    /** The addon name GTNH Voice knows BeCom by; radio activations derive their wire id from it. */
    public static final String ADDON = "BeCom";

    private static IVoiceAddon addon;

    private ClientAudio() {}

    public static IVoiceAddon addon() {
        return addon;
    }

    public static void register() {
        addon = GtnhVoiceClient.addon(ADDON)
            .description("Better Communications: telephones, radios and satellites")
            .register();
        addon.audio()
            .playbackChain(
                // The talking animation first, so it measures the voice as it arrived.
                chain -> chain.stage(TalkMeter::new)
                    .when(frame -> callLevel(frame) == SignalLevel.LOW, line(LineProfile.CALL_LOW))
                    .when(frame -> callLevel(frame) == SignalLevel.MEDIUM, line(LineProfile.CALL_MEDIUM))
                    .when(frame -> callLevel(frame) == SignalLevel.HIGH, line(LineProfile.CALL_HIGH))
                    .when(frame -> radioLevel(frame) == SignalLevel.LOW, line(LineProfile.RADIO_LOW))
                    .when(frame -> radioLevel(frame) == SignalLevel.MEDIUM, line(LineProfile.RADIO_MEDIUM))
                    .stage(DistanceFade::new))
            .done();
    }

    /** A branch that runs a source's frames through its own line of this profile. */
    private static Consumer<IPcmChain> line(LineProfile profile) {
        return branch -> branch.stage(() -> new LineStage(profile));
    }

    private static SignalLevel callLevel(IPlaybackFrame frame) {
        if (!CallGroup.NAME.equals(frame.groupName())) return SignalLevel.NONE;
        return ClientLevels.call(frame.sourceId(), frame.groupName());
    }

    private static SignalLevel radioLevel(IPlaybackFrame frame) {
        String group = frame.groupName();
        if (group == null || !group.startsWith(RadioGroup.PREFIX)) return SignalLevel.NONE;
        return ClientLevels.radio(frame.sourceId(), group);
    }
}
