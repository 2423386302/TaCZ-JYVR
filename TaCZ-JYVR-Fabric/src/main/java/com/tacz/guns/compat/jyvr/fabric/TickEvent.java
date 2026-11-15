package com.tacz.guns.compat.jyvr.fabric;
import net.minecraft.world.entity.player.Player;
/** Internal tick data; Fabric callbacks supply the exact phase explicitly. */
public final class TickEvent {
    public enum Phase { START, END }
    public static final class ClientTickEvent {
        public final Phase phase;
        public ClientTickEvent(Phase phase) {this.phase=phase;}
    }
    public static final class PlayerTickEvent {
        public final Phase phase;
        public final Player player;
        public PlayerTickEvent(Player player, Phase phase) {this.player=player;this.phase=phase;}
    }
}
