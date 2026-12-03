package com.pixy.bot;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** Finds standable ground (solid floor + 2 free blocks, no lava) in a column. Same checks the navigator uses. */
final class WorldSpots {
    private WorldSpots() { }

    private static boolean solid(Level l, int x, int y, int z) {
        BlockPos p = new BlockPos(x, y, z);
        BlockState s = l.getBlockState(p);
        return !s.getCollisionShape(l, p).isEmpty();
    }

    /** @return feet-level Y of a standable spot within +2 / -6 blocks of fromY, or Integer.MIN_VALUE */
    static int standY(Level l, int x, int fromY, int z) {
        if (!l.hasChunkAt(new BlockPos(x, fromY, z))) return Integer.MIN_VALUE;
        for (int yy = fromY + 2; yy >= fromY - 6; yy--) {
            if (l.getBlockState(new BlockPos(x, yy + 1, z)).getFluidState().is(FluidTags.LAVA)) return Integer.MIN_VALUE;
            if (solid(l, x, yy, z) && !solid(l, x, yy + 1, z) && !solid(l, x, yy + 2, z)) return yy + 1;
        }
        return Integer.MIN_VALUE;
    }
}
