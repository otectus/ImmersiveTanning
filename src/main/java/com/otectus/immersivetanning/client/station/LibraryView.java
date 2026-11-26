package com.otectus.immersivetanning.client.station;

import com.otectus.immersivetanning.compat.diegesis.HostedStation;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;

/**
 * What {@link ViewHosts} needs of the library that can show a focused view: sessions to begin, shots to aim its camera
 * at, and its word on how they stand. Names no type of the library's; implemented by {@code client/compat/diegesis}.
 * Any method may throw: the caller turns the library off.
 */
public interface LibraryView {
    /** Whether its camera is at a station, any mod's, or still on its way to or from one. */
    boolean busy();

    /** Whether it is the station at {@code pos} its camera is at, on its way to or from. */
    boolean at(BlockPos pos);

    /** Whether it is a station of another mod's. */
    boolean elsewhere();

    /** Whether the server let this player in at {@code pos} and the session has not ended. */
    boolean confirmed(BlockPos pos);

    /** How far its camera has come to the station, 0 to 1. */
    float arrival();

    /**
     * Begins a session at a station, framed by a shot. False when the library does not take it, and nothing was changed.
     * Its own screen stands in front afterwards.
     */
    boolean begin(HostedStation station, BlockPos pos, StationShots.Task task, StationShots.Shot shot);

    /** Turns the camera of the session to another shot, at once (within a frame or two). */
    void aim(StationShots.Task task, StationShots.Shot shot);

    /** Whether a screen is the one the library opens for a session. */
    boolean ownScreen(@Nullable Screen screen);

    /** Before each frame, whether or not a view is open. */
    void frame();

    /** The shots were reloaded or a setting changed: what a station that appears from now on is framed by. */
    void refresh();

    /** The level or the connection is gone. */
    void reset();
}
