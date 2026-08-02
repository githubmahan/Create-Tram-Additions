package hu.qliqs;

import com.mojang.logging.LogUtils;
import com.simibubi.create.Create;
import hu.qliqs.mixin_interfaces.TrainACInterface;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.java_websocket.exceptions.WebsocketNotConnectedException;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

import static hu.qliqs.MessageMaker.makeMessage;
import static hu.qliqs.TramAdditions.*;
import static hu.qliqs.Utils.isWaypointing;

public class WorldTick {
    private static int tickCounter = 0;
    private static int reconnectCounter = 0;

    public static void onWorldTick(MinecraftServer server) {
        if (server == null || server.overworld() == null) return;

        tickCounter++;
        if (tickCounter >= 20) {
            tickCounter = 0;

            ServerLevel world = server.overworld();
            long dayTime = world.getDayTime();
            long normalizedTime = (dayTime + 6000) % 24000;

            int hours = (int)(normalizedTime / 1000);
            int minutes = (int)((normalizedTime % 1000) * 60 / 1000);
            String mcTime = String.format("%02d:%02d", hours, minutes);

            try {
                if (wsclient != null && wsclient.isOpen()) {
                    wsclient.send("SEND|ALL|false|TIME;%s".formatted(mcTime));
                }
            } catch (Exception e) {
                reconnectCounter += 1;
                if(reconnectCounter > 5) {
                    reconnectCounter = 0;
                    userPinMap.clear();
                    wsclient = new WsClient(URI.create("wss://neebooo.is-a.dev/ws"));
                    wsclient.connect();
                }
            }
        }

        if (Create.RAILWAYS == null || Create.RAILWAYS.trains == null) return;

        Create.RAILWAYS.trains.values().forEach(train -> {
            if (train == null) return;

            if (!hasAnnouncedNextStation.containsKey(train.id)) hasAnnouncedNextStation.put(train.id, false);
            if (!hasAnnouncedCurrentStation.containsKey(train.id)) hasAnnouncedCurrentStation.put(train.id, false);

            TrainACInterface trainACI;
            try {
                trainACI = (TrainACInterface) train;
            } catch (ClassCastException cce) {
                return;
            }

            if (train.getCurrentStation() == null && !isWaypointing(train)) {
                hasAnnouncedCurrentStation.replace(train.id, false);

                if (train.navigation != null && train.navigation.destination != null && !hasAnnouncedNextStation.get(train.id)) {
                    if (train.navigation.destination.id == null) return;

                    String msg = makeMessage(train.navigation.destination.id, train.navigation.destination.name, false, train);
                    if (msg == null || msg.isEmpty()) return;

                    broadcastStationSound(train, msg, trainACI);
                    hasAnnouncedNextStation.replace(train.id, true);
                }
            } else if (train.getCurrentStation() != null) {
//                if (!hasAnnouncedCurrentStation.get(train.id) && !isWaypointing(train)) {
//                    if (train.getCurrentStation().id == null) return;
//
//                    String msg = makeMessage(train.getCurrentStation().id, train.getCurrentStation().name, true, train);
//                    if (msg == null || msg.isEmpty()) return;
//
//                    broadcastStationSound(train, msg, trainACI);
//                    hasAnnouncedCurrentStation.replace(train.id, true);
//                }
                hasAnnouncedNextStation.replace(train.id, false);
            }
        });
    }

    private static void broadcastStationSound(com.simibubi.create.content.trains.entity.Train train, String msg, TrainACInterface trainACI) {
        List<ServerPlayer> playerList = new ArrayList<>();
        train.carriages.forEach(carriage -> {
            if (carriage != null) {
                carriage.forEachPresentEntity(entity -> {
                    entity.getIndirectPassengers().forEach(p -> {
                        if (p instanceof ServerPlayer) playerList.add((ServerPlayer) p);
                    });
                });
            }
        });

        if (!playerList.isEmpty()) {
            ServerPlayer[] serverPlayers = playerList.toArray(new ServerPlayer[0]);
            Utils.playSound(msg, trainACI.createTramAdditions$getVoiceRole(), serverPlayers);
        }
    }
}