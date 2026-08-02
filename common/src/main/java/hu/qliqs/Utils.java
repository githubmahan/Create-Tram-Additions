package hu.qliqs;

import com.mojang.logging.LogUtils;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.schedule.destination.ScheduleInstruction;
import de.mrjulsen.dragnsounds.api.ServerApi;
import de.mrjulsen.dragnsounds.core.data.PlaybackConfig;
import de.mrjulsen.dragnsounds.core.ffmpeg.AudioSettings;
import de.mrjulsen.dragnsounds.core.ffmpeg.EChannels;
import hu.qliqs.config.ModServerConfig;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.createmod.catnip.data.Pair;
import javax.sound.sampled.*;
import java.io.BufferedInputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import static com.simibubi.create.content.trains.schedule.Schedule.INSTRUCTION_TYPES;


public class Utils {
    private static final int CONNECT_TIMEOUT_MS = 3000;
    private static final int READ_TIMEOUT_MS = 10000;

    private static final ExecutorService TTS_EXECUTOR = Executors.newCachedThreadPool(runnable -> {
        Thread thread = new Thread(runnable, "tram_additions-tts");
        // Daemon so a hung request can never keep the JVM from shutting down.
        thread.setDaemon(true);
        return thread;
    });

    public static String getAPIEndpoint() {
        return ModServerConfig.TTS_SERVER.get();
    }

    /**
     * Requests the announcement audio and hands it to DragNSounds.
     * <p>
     * Most callers run on the server thread ({@code AnnounceInstruction#execute} via
     * {@code Train#tick}, and {@code WorldTick#onWorldTick}), so the HTTP request is
     * dispatched to a background thread. Performing it inline stalls the entire server
     * for as long as the TTS endpoint takes to answer, and with no timeout set a slow or
     * unreachable endpoint stalls it indefinitely.
     * <p>
     * {@code ServerApi.playSoundOnce} already does its own work on a thread it spawns
     * itself, so moving this call off the server thread does not change its behaviour.
     */
    public static void playSound(String message, String language, ServerPlayer[] players) {
        TTS_EXECUTOR.execute(() -> requestAndPlaySound(message, language, players));
    }

    private static void requestAndPlaySound(String message, String language, ServerPlayer[] players) {
        try {
            URL url = new URL(Utils.getAPIEndpoint() + "/?text=" + URLEncoder.encode(message, StandardCharsets.UTF_8) + "&lang=" + URLEncoder.encode(language, StandardCharsets.UTF_8));
            HttpURLConnection con = (HttpURLConnection) url.openConnection();
            con.setRequestMethod("GET");
            con.setConnectTimeout(CONNECT_TIMEOUT_MS);
            con.setReadTimeout(READ_TIMEOUT_MS);
            InputStream inputStream = con.getInputStream();
            InputStream bufferedIn = new BufferedInputStream(inputStream);
            ServerApi.playSoundOnce(bufferedIn,new AudioSettings(EChannels.STEREO,64000,22050,(byte)5), PlaybackConfig.defaultUI(1,1,0),players,(player, l, eSoundPlaybackStatus) -> {},null,statusResult -> {System.out.println(statusResult.message());});
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void registerInstruction(String name, Supplier<? extends ScheduleInstruction> factory) {
        INSTRUCTION_TYPES.add(Pair.of(new ResourceLocation(TramAdditions.MOD_ID, name), factory));
    }

    public static boolean isWaypointing(Train train){
        if (train == null || train.runtime == null || train.runtime.getSchedule() == null ){
            return false;
        }

        if (train.runtime.getSchedule().entries.size() <= train.runtime.currentEntry) {
            return false;
        }

        return Objects.equals(train.runtime.getSchedule().entries.get(train.runtime.currentEntry).instruction.getId(), new ResourceLocation("railways", "waypoint_destination"));
    }
}
