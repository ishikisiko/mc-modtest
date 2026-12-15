package com.example.yuanxian.regiongen;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.IntBinaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;

/** Writes one chunk column per callback; never acquires a neighbouring chunk or rebuilds FULL chunks. */
public final class BayTerracesPiece extends StructurePiece {
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private final BlockPos origin;
    private final long siteSeed;
    private final int rotation;

    public BayTerracesPiece(BlockPos origin, long siteSeed, int rotation, int minY, int maxY) {
        super(BayTerracesStructures.PIECE.get(), 0, bounds(origin, minY, maxY));
        this.origin = origin;
        this.siteSeed = siteSeed;
        this.rotation = rotation;
    }

    public BayTerracesPiece(CompoundTag tag) {
        super(BayTerracesStructures.PIECE.get(), tag);
        var layout = BayTerracesLayout.current();
        if (!tag.getString("layout_hash").equals(layout.layoutHash))
            throw new IllegalStateException("Bay settlement asset version differs from saved structure; restore matching assets");
        origin = new BlockPos(tag.getInt("ox"), tag.getInt("oy"), tag.getInt("oz"));
        siteSeed = tag.getLong("site_seed");
        rotation = tag.getInt("rotation");
        if (rotation < 0 || rotation > 3 || Math.floorMod(origin.getX(), 16) != 0 || Math.floorMod(origin.getZ(), 16) != 0)
            throw new IllegalArgumentException("Invalid saved bay structure transform");
    }

    private static BoundingBox bounds(BlockPos origin, int minY, int maxY) {
        var layout = BayTerracesLayout.current();
        return new BoundingBox(origin.getX() - layout.margin, minY, origin.getZ() - layout.margin,
                origin.getX() + layout.size + layout.margin - 1, maxY,
                origin.getZ() + layout.size + layout.margin - 1);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putString("layout_hash", BayTerracesLayout.current().layoutHash);
        tag.putInt("ox", origin.getX()); tag.putInt("oy", origin.getY()); tag.putInt("oz", origin.getZ());
        tag.putLong("site_seed", siteSeed); tag.putInt("rotation", rotation);
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator,
                            RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos pivot) {
        var clip=ownedBounds(box,chunk);
        if(clip==null)return;
        try (var scope = BayTerracesGuard.ownSlice(level, clip)) {
            // /place structure uses the live level and does not pass through the carver stage.
            if (!(level instanceof WorldGenRegion)) {
                var noise=level.getLevel().getChunkSource().randomState();
                placeTerrain(level,generator.getSeaLevel(),clip,
                        (x,z)->generator.getBaseHeight(x,z,Heightmap.Types.WORLD_SURFACE_WG,level,noise),
                        (at,state)->level.setBlock(at,state,FLAGS));
            }
            placeOverlay(level,clip,chunk);
        }
    }

    /** 在装饰前整地，邻块的树也能看到完成的坡面。 */
    public void prepareTerrain(WorldGenLevel level, ChunkGenerator generator, ChunkAccess chunk) {
        var clip=ownedBounds(boundingBox,chunk.getPos());
        if(clip==null)return;
        // NOISE 和 SURFACE 已生成当前列。使用装饰前的实际地表接坡，免去逐列重算原版噪声。
        placeTerrain(level,generator.getSeaLevel(),clip,
                (x,z)->chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG,x&15,z&15)+1,
                (at,state)->{
                    chunk.setBlockState(at,state,false);
                    if (!state.getFluidState().isEmpty()) chunk.markPosForPostprocessing(at);
                });
        Heightmap.primeHeightmaps(chunk,java.util.EnumSet.of(Heightmap.Types.WORLD_SURFACE_WG,Heightmap.Types.OCEAN_FLOOR_WG));
    }

    public void placePrepared(WorldGenLevel level, BoundingBox box, ChunkPos chunk) {
        var clip=ownedBounds(box,chunk);
        if(clip==null)return;
        try (var scope = BayTerracesGuard.ownSlice(level, clip)) {
            placeOverlay(level,clip,chunk);
        }
    }

    public BayTerracesGuard.Reservation reservation() {
        var layout = BayTerracesLayout.current();int inset = layout.blendWidth - layout.margin;
        return new BayTerracesGuard.Reservation(origin.getX()+inset, origin.getY()+layout.baseY,
                origin.getZ()+inset, origin.getX()+layout.size-inset-1, origin.getZ()+layout.size-inset-1, at -> {
                    var local=layout.inverse(at.getX()-origin.getX(),at.getZ()-origin.getZ(),rotation);
                    return layout.decorationColumns.contains(local.x(),local.z());
                });
    }

    private BoundingBox ownedBounds(BoundingBox box, ChunkPos chunk) {
        int minX = Math.max(box.minX(), Math.max(chunk.getMinBlockX(), boundingBox.minX()));
        int maxX = Math.min(box.maxX(), Math.min(chunk.getMaxBlockX(), boundingBox.maxX()));
        int minZ = Math.max(box.minZ(), Math.max(chunk.getMinBlockZ(), boundingBox.minZ()));
        int maxZ = Math.min(box.maxZ(), Math.min(chunk.getMaxBlockZ(), boundingBox.maxZ()));
        return minX>maxX||minZ>maxZ ? null : new BoundingBox(minX,box.minY(),minZ,maxX,box.maxY(),maxZ);
    }

    private void placeTerrain(WorldGenLevel level, int seaLevel, BoundingBox clip, IntBinaryOperator surfaceBeforeGrading,
                              BiConsumer<BlockPos,BlockState> write) {
        var layout = BayTerracesLayout.current();
        Map<String, BlockState> materials = new HashMap<>();
        for (String name : new String[]{"ground", "soil", "rock", "bank", "court", "road", "water"}) {
            String id = layout.material(name);
            materials.put(id, BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id)).defaultBlockState());
        }
        BlockState rock = materials.get(layout.material("rock")), soil = materials.get(layout.material("soil"));
        BlockState water = materials.get(layout.material("water")), air = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos position = new BlockPos.MutableBlockPos();
        for (int z = clip.minZ(); z <= clip.maxZ(); z++) for (int x = clip.minX(); x <= clip.maxX(); x++) {
            var local = layout.inverse(x - origin.getX(), z - origin.getZ(), rotation);
            double weight=layout.weight(local.x(),local.z());
            if (weight == 0) continue;
            int natural = surfaceBeforeGrading.applyAsInt(x,z);
            int surface = layout.surface(local.x(), local.z(), natural, origin.getY());
            int waterY = weight == 1 ? layout.waterY + origin.getY() : seaLevel;
            BlockState top = materials.get(layout.surfaceMaterial(local.x(), local.z(), surface, origin.getY()));
            int bottom = Math.max(level.getMinBuildHeight(), Math.min(natural, surface) - layout.soilDepth);
            int ceiling = Math.min(level.getMaxBuildHeight() - 1,
                    Math.max(natural, origin.getY() + layout.baseY + layout.height));
            for (int y = bottom; y <= ceiling; y++) {
                BlockState state = y < surface - layout.soilDepth ? rock : y < surface - 1 ? soil
                        : y == surface - 1 ? top : y < waterY ? water : air;
                position.set(x, y, z);
                if (clip.isInside(position)) write.accept(position,state);
            }
        }
    }

    private void placeOverlay(WorldGenLevel level, BoundingBox clip, ChunkPos chunk) {
        var layout = BayTerracesLayout.current();
        // Rotations map every aligned 16x16 source slice into one aligned world chunk.
        var local = layout.inverse(chunk.getMinBlockX() - origin.getX(), chunk.getMinBlockZ() - origin.getZ(), rotation);
        int tx = Math.floorDiv(local.x(), 16) * 16, tz = Math.floorDiv(local.z(), 16) * 16;
        var tile = layout.tile(tx, tz);
        if (tile != null) placeTemplate(level,clip,layout,tile,tx,tz);
        com.example.yuanxian.sim.runtime.economy.SettlementNoticeBoard.place(level,clip,origin,rotation);
    }

    private void placeTemplate(WorldGenLevel level, BoundingBox clip, BayTerracesLayout layout,
                               BayTerracesLayout.Tile tile, int tx, int tz) {
        ResourceLocation id = ResourceLocation.parse(tile.template());
        verify(level, id, tile.sha256());
        var template = level.getLevel().getStructureManager().get(id)
                .orElseThrow(() -> new IllegalStateException("Missing bay template " + id));
        if (template.getSize().getX() != 16 || template.getSize().getZ() != 16 || template.getSize().getY() != layout.height)
            throw new IllegalStateException("Invalid bay tile size " + id);
        var rotated = layout.rotate(tx, tz, rotation);
        BlockPos at = new BlockPos(origin.getX() + rotated.x(), origin.getY() + layout.baseY, origin.getZ() + rotated.z());
        Rotation facing = switch (rotation) {
            case 1 -> Rotation.CLOCKWISE_90; case 2 -> Rotation.CLOCKWISE_180;
            case 3 -> Rotation.COUNTERCLOCKWISE_90; default -> Rotation.NONE;
        };
        var settings = new StructurePlaceSettings().setBoundingBox(clip).setRotation(facing)
                .setKnownShape(true).setIgnoreEntities(true);
        if (!template.placeInWorld(level, at, at, settings, RandomSource.create(siteSeed ^ ((long) tx << 32) ^ tz), FLAGS))
            throw new IllegalStateException("Bay template placement failed " + id);
    }

    private static void verify(WorldGenLevel level, ResourceLocation id, String expected) {
        ResourceLocation file = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "structure/" + id.getPath() + ".nbt");
        try (var input = level.getLevel().getServer().getResourceManager().getResourceOrThrow(file).open()) {
            String actual = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(input.readAllBytes()));
            if (!actual.equals(expected)) throw new IllegalStateException("Bay template hash differs: " + file);
        } catch (IOException | NoSuchAlgorithmException e) {
            throw new IllegalStateException("Cannot verify bay template " + file, e);
        }
    }
}
