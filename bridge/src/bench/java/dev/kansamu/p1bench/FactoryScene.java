package dev.kansamu.p1bench;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** The immutable plan is also the list of client-side block entities to audit. */
final class FactoryScene {
    private record Part(BlockPos pos, BlockState state, String id, int rpm) {}
    private final List<Part> parts;

    private FactoryScene(List<Part> parts) {
        this.parts = List.copyOf(parts);
    }

    private static BlockState create(String id) {
        var key = ResourceLocation.fromNamespaceAndPath("create", id);
        return BuiltInRegistries.BLOCK.getOptional(key).orElseThrow().defaultBlockState();
    }

    private static Part rotor(BlockPos pos, String id, Direction.Axis axis, int rpm) {
        return new Part(pos, create(id).setValue(BlockStateProperties.AXIS, axis), id, rpm);
    }

    private static Part motor(BlockPos pos, Direction direction) {
        return new Part(pos, create("creative_motor").setValue(BlockStateProperties.FACING, direction),
                "creative_motor", 16);
    }

    // Each bay has three gear pairs with a second small gear on the output.
    // Mesh diagonally from large to small, then horizontally from small to small.
    static FactoryScene build(ServerLevel level) {
        buildHall(level);
        var parts = new ArrayList<Part>();
        var motors = new ArrayList<Part>();
        for (int row = 0; row < 10; row++) {
            for (int column = 0; column < 14; column++) {
                int x = -30 + 4 * column + column / 2;
                int y = -57 + 3 * row + row / 2;
                motors.add(motor(new BlockPos(x, y, -8), Direction.SOUTH));
                for (int z = -7; z <= 1; z++) {
                    var p = new BlockPos(x, y, z);
                    if (z == -5 || z == -2 || z == 1) {
                        parts.add(rotor(p, "large_cogwheel", Direction.Axis.Z, 16));
                        parts.add(rotor(p.offset(1, 1, 0), "cogwheel", Direction.Axis.Z, 32));
                        parts.add(rotor(p.offset(2, 1, 0), "cogwheel", Direction.Axis.Z, 32));
                    } else {
                        parts.add(rotor(p, "shaft", Direction.Axis.Z, 16));
                    }
                }
                for (int z = 2; z <= 4; z++) {
                    parts.add(rotor(new BlockPos(x + 2, y + 1, z),
                            z == 4 ? "cogwheel" : "shaft", Direction.Axis.Z, 32));
                }
            }
        }

        // Expose the sides of shafts and the motors in four long horizontal galleries.
        for (int y = -52; y <= -31; y += 7) {
            motors.add(motor(new BlockPos(-31, y, 6), Direction.EAST));
            for (int x = -30; x <= 31; x++) {
                parts.add(rotor(new BlockPos(x, y, 6), (x + 27) % 9 == 0 ? "cogwheel" : "shaft",
                        Direction.Axis.X, 16));
            }
        }
        parts.addAll(motors); // Let Create propagate power only after the trains are complete.
        for (Part part : parts) {
            if (!level.isEmptyBlock(part.pos) || !level.setBlockAndUpdate(part.pos, part.state)) {
                throw new IllegalStateException("Cannot place " + part.id + " at " + part.pos);
            }
        }
        return new FactoryScene(parts);
    }

    private static void buildHall(ServerLevel level) {
        for (int x = -33; x <= 33; x++) {
            boolean pillar = Math.floorMod(x + 32, 9) == 0 || x == 32;
            for (int y = -59; y <= -23; y++) {
                boolean beam = Math.floorMod(y + 59, 7) == 0 || y == -23;
                Block wall = pillar || beam ? Blocks.POLISHED_DEEPSLATE
                        : (x % 4 == 0 && y % 4 == 0 ? Blocks.SEA_LANTERN : Blocks.DEEPSLATE_TILES);
                place(level, x, y, -9, wall);
                if (pillar) {
                    place(level, x, y, -1, beam ? Blocks.OCHRE_FROGLIGHT : Blocks.WAXED_CUT_COPPER);
                }
                if (beam) {
                    place(level, x, y, -3, pillar ? Blocks.SEA_LANTERN : Blocks.POLISHED_ANDESITE);
                }
            }
            for (int z = -9; z <= 15; z++) {
                Block floor = z == 8 || z == 12 ? (Math.floorMod(x, 4) < 2
                        ? Blocks.YELLOW_CONCRETE : Blocks.BLACK_CONCRETE)
                        : (pillar || z % 5 == 0 ? Blocks.SMOOTH_STONE : Blocks.POLISHED_DEEPSLATE);
                place(level, x, -60, z, floor);
                if (pillar || z == 5 || z == -8) {
                    place(level, x, -22, z, z == 5 && pillar ? Blocks.OCHRE_FROGLIGHT : Blocks.DEEPSLATE_BRICKS);
                }
            }
        }
    }

    private static void place(ServerLevel level, int x, int y, int z, Block block) {
        level.setBlock(new BlockPos(x, y, z), block.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    record Audit(int expected, int present, int moving, int correct, int shafts, int small, int large,
                 int motors, String firstError) {
        boolean ready() { return correct == expected; }
    }

    // Read actual signed client RPM, never infer a measured speed from the layout.
    Audit inspect(Level level, String phase, StringBuilder csv) {
        int present = 0, moving = 0, correct = 0, shafts = 0, small = 0, large = 0, motors = 0;
        String firstError = null;
        for (Part part : parts) {
            BlockPos p = part.pos;
            float speed = Float.NaN;
            if (level.hasChunkAt(p) && level.getBlockState(p).equals(part.state)
                    && level.getBlockEntity(p) instanceof KineticBlockEntity entity && !entity.isRemoved()) {
                present++;
                speed = entity.getSpeed();
                switch (part.id) {
                    case "shaft" -> shafts++;
                    case "cogwheel" -> small++;
                    case "large_cogwheel" -> large++;
                    case "creative_motor" -> motors++;
                }
                if (Float.isFinite(speed) && speed != 0) moving++;
            }
            if (Math.abs(speed) == part.rpm) correct++;
            else if (firstError == null) firstError = part.id + " " + p + " rpm=" + speed;
            if (csv != null) {
                csv.append(phase).append(',').append(p.getX()).append(',').append(p.getY()).append(',')
                        .append(p.getZ()).append(',').append(part.id).append(',').append(speed).append(',')
                        .append(part.rpm).append('\n');
            }
        }
        return new Audit(parts.size(), present, moving, correct, shafts, small, large, motors, firstError);
    }
}
