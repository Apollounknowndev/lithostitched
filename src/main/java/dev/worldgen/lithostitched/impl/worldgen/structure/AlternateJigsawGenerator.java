package dev.worldgen.lithostitched.impl.worldgen.structure;

import com.google.common.collect.Lists;
import dev.worldgen.lithostitched.impl.Lithostitched;
import dev.worldgen.lithostitched.api.worldgen.structure.MaxDistanceFromCenter;
import dev.worldgen.lithostitched.impl.duck.StructurePoolAccess;
import dev.worldgen.lithostitched.impl.worldgen.poolelement.DelegatingConfig;
import dev.worldgen.lithostitched.impl.worldgen.poolelement.DelegatingPoolElement;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.Pools;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.util.SequencedPriorityIterator;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.pools.*;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool.Projection;
import net.minecraft.world.level.levelgen.structure.pools.alias.PoolAliasLookup;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.JigsawBlockInfo;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.phys.AABB;
import org.apache.commons.lang3.mutable.MutableObject;

import java.util.*;

public class AlternateJigsawGenerator {
    public static Optional<Structure.GenerationStub> generate(Structure.GenerationContext context, AlternateJigsawConfig config, boolean vanilla, int size, BlockPos pos, PoolAliasLookup aliasLookup) {
        HolderGetter.Provider registries = context.registryAccess();
        ChunkGenerator chunkGenerator = context.chunkGenerator();
        StructureTemplateManager structureTemplateManager = context.structureTemplateManager();
        LevelHeightAccessor heightLimitView = context.heightAccessor();
        WorldgenRandom random = context.random();

        HolderGetter<StructureTemplatePool> pools = registries.lookupOrThrow(Registries.TEMPLATE_POOL);
        Rotation rotation = config.fixedRotation() ? Rotation.NONE : Rotation.getRandom(random);
	    StructureTemplatePool centerPool = config.startPool().unwrapKey()
		    .flatMap(key -> pools.get(aliasLookup.lookup(key)))
		    .map(Holder::value)
		    .orElse(config.startPool().value());
	    StructurePoolElement centerElement = centerPool.getRandomTemplate(random);

        if (centerElement == EmptyPoolElement.INSTANCE) {
            return Optional.empty();
        }

        BlockPos startPos;
        Optional<Identifier> startJigsawName = config.startJigsawName();
        if (startJigsawName.isPresent()) {
            Identifier identifier = startJigsawName.get();
            Optional<BlockPos> optional = findNamedJigsaw(centerElement, identifier, pos, rotation, structureTemplateManager, random);
            if (optional.isEmpty()) {
                Lithostitched.LOGGER.error("No starting jigsaw {} found in start pool {}", identifier, config.startPool().unwrapKey().map((key) -> key.identifier().toString()).orElse("<unregistered>"));
                return Optional.empty();
            }

            startPos = optional.get();
        } else {
            startPos = pos;
        }

        Vec3i vec3i = startPos.subtract(pos);
        BlockPos blockPos2 = pos.subtract(vec3i);
        PoolElementStructurePiece piece = new PoolElementStructurePiece(structureTemplateManager, centerElement, blockPos2, centerElement.getGroundLevelDelta(), rotation, centerElement.getBoundingBox(structureTemplateManager, blockPos2, rotation), config.liquidSettings());
        BoundingBox blockBox = piece.getBoundingBox();
        int originX = (blockBox.maxX() + blockBox.minX()) / 2;
        int originZ = (blockBox.maxZ() + blockBox.minZ()) / 2;
        Optional<Integer> y;
        y = config.startProjection().map(
            either -> {
                if (!context.couldStructureExistInColumn(originX, originZ, heightLimitView.getMinY(), heightLimitView.getMaxY())) {
                    return Optional.<Integer>empty();
                }
                return either.map(
                    snap -> snap.findY(new BlockPos(originX, blockPos2.getY(), originZ), context, heightLimitView, context.randomState()),
                    type -> Optional.of(pos.getY() + chunkGenerator.getFirstFreeHeight(originX, originZ, type, heightLimitView, context.randomState()))
                );
            }
        ).orElseGet(() -> Optional.of(blockPos2.getY()));

        if (y.isEmpty()) return Optional.empty();

        int l = blockBox.minY() + piece.getGroundLevelDelta();
        piece.move(0, y.get() - l, 0);

        if (pieceWithinPaddingBounds(heightLimitView, config.dimensionPadding(), piece.getBoundingBox())) {
            return Optional.empty();
        }

        int originY = y.get() + vec3i.getY();
        return centerElement.getCornerConstraint().isPresent()
	        && !centerElement.getCornerConstraint().get().test(piece.getBoundingBox(), context.randomState())
	        ? Optional.empty()
	        : Optional.of(new Structure.GenerationStub(new BlockPos(originX, originY, originZ), (collector) -> {
            List<PoolElementStructurePiece> list = Lists.newArrayList();
            list.add(piece);
            if (size > 0) {
                MaxDistanceFromCenter maxDistance = config.maxDistanceFromCenter();
                AABB box = new AABB(
                        originX - maxDistance.horizontal(),
                        Math.max(originY - maxDistance.vertical(), heightLimitView.getMinY() + config.dimensionPadding().bottom()),
                        originZ - maxDistance.horizontal(),
                        originX + maxDistance.horizontal() + 1,
                        Math.min(originY + maxDistance.vertical() + 1, heightLimitView.getMaxY() - config.dimensionPadding().top()),
                        originZ + maxDistance.horizontal() + 1
                );
                BoxOctree boxOctree = new BoxOctree(box);
                if (!getConfig(centerElement).otherPiecesCanIntersect()) {
                    boxOctree.addBox(AABB.of(blockBox));
                }
                generatePieces(context, vanilla, size, config.useExpansionHack(), chunkGenerator, structureTemplateManager, heightLimitView, random, pools, piece, list, boxOctree, aliasLookup, config.liquidSettings());
            }
            Objects.requireNonNull(collector);
            list.forEach(collector::addPiece);
        }));
    }

    private static boolean pieceWithinPaddingBounds(LevelHeightAccessor levelHeightAccessor, DimensionPadding dimensionPadding, BoundingBox boundingBox) {
        if (dimensionPadding == DimensionPadding.ZERO) {
            return false;
        } else {
            int minY = levelHeightAccessor.getMinY() + dimensionPadding.bottom();
            int maxY = levelHeightAccessor.getMaxY() - dimensionPadding.top();
            return boundingBox.minY() < minY || boundingBox.maxY() > maxY;
        }
    }

    private static Optional<BlockPos> findNamedJigsaw(StructurePoolElement pool, Identifier name, BlockPos pos, Rotation rotation, StructureTemplateManager structureManager, WorldgenRandom random) {
        List<JigsawBlockInfo> list = pool.getShuffledJigsawBlocks(structureManager, pos, rotation, random);

        for (JigsawBlockInfo jigsawBlock : list) {
            if (name.equals(jigsawBlock.name())) {
                return Optional.of(jigsawBlock.pos());
            }
        }

        return Optional.empty();
    }

    private static void generatePieces(Structure.GenerationContext context, boolean vanilla, int maxSize, boolean useExpansionHack, ChunkGenerator chunkGenerator, StructureTemplateManager structureTemplateManager, LevelHeightAccessor heightLimitView, RandomSource random, HolderGetter<StructureTemplatePool> structurePoolRegistry, PoolElementStructurePiece firstPiece, List<PoolElementStructurePiece> pieces, BoxOctree boxOctree, PoolAliasLookup aliasLookup, LiquidSettings liquidSettings) {
        StructurePoolGenerator generator = new StructurePoolGenerator(context, vanilla, structurePoolRegistry, maxSize, chunkGenerator, structureTemplateManager, pieces, random);
        generator.generatePiece(firstPiece, boxOctree, 0, useExpansionHack, heightLimitView, aliasLookup, liquidSettings);

        while(generator.pieces.hasNext()) {
            PieceState pieceState = generator.pieces.next();
            generator.generatePiece(pieceState.piece, pieceState.octree, pieceState.currentSize, useExpansionHack, heightLimitView, aliasLookup, liquidSettings);
        }
    }

    private static DelegatingConfig getConfig(StructurePoolElement element) {
        return element instanceof DelegatingPoolElement delegating ? delegating.config() : new DelegatingConfig(element);
    }

    static final class StructurePoolGenerator {
        private final Structure.GenerationContext context;
        private final boolean vanilla;
        private final HolderGetter<StructureTemplatePool> registry;
        private final int maxSize;
        private final ChunkGenerator chunkGenerator;
        private final StructureTemplateManager structureTemplateManager;
        private final List<? super PoolElementStructurePiece> piecesToPlace;
        private final RandomSource random;
        private final Map<Identifier, Integer> groupCounts = new HashMap<>();
        final SequencedPriorityIterator<PieceState> pieces = new SequencedPriorityIterator<>();

        private StructurePoolGenerator(Structure.GenerationContext context, boolean vanilla, HolderGetter<StructureTemplatePool> registry, int maxSize, ChunkGenerator chunkGenerator, StructureTemplateManager structureTemplateManager, List<? super PoolElementStructurePiece> children, RandomSource random) {
            this.context = context;
            this.vanilla = vanilla;
            this.registry = registry;
            this.maxSize = maxSize;
            this.chunkGenerator = chunkGenerator;
            this.structureTemplateManager = structureTemplateManager;
            this.piecesToPlace = children;
            this.random = random;
        }

        private void generatePiece(PoolElementStructurePiece parentPiece, BoxOctree parentOctree, int depth, boolean useExpansionHack, LevelHeightAccessor world, PoolAliasLookup aliasLookup, LiquidSettings liquidSettings) {
            StructurePoolElement anchorElement = parentPiece.getElement();
            BoundingBox parentBoundingBox = parentPiece.getBoundingBox();
            BoxOctree directParentOctree = null;

            for (JigsawBlockInfo anchorJigsaw : anchorElement.getShuffledJigsawBlocks(this.structureTemplateManager, parentPiece.getPosition(), parentPiece.getRotation(), this.random)) {
                BlockPos candidateConnectorPos = adjustJigsawPos(anchorJigsaw);
                Holder<StructureTemplatePool> poolEntry = getTemplatePoolHolder(aliasLookup.lookup(anchorJigsaw.pool()), candidateConnectorPos);
                if (poolEntry == null) continue;
                boolean connectorInParentBoundingBox = parentBoundingBox.isInside(candidateConnectorPos);

                BoxOctree octree;
                if (connectorInParentBoundingBox && !getConfig(anchorElement).otherPiecesCanIntersect()) {
                    if (directParentOctree == null) {
                        directParentOctree = new BoxOctree(AABB.of(parentBoundingBox));
                    }
                    octree = directParentOctree;
                } else {
                    octree = parentOctree;
                }

                MutableObject<List<ResourceKey<StructureTemplatePool>>> checkedPools = new MutableObject<>(new ArrayList<>());
                findAndTestChildCandidates(poolEntry, checkedPools, parentPiece, anchorJigsaw, octree, -1, depth, useExpansionHack, world, true, aliasLookup, liquidSettings);
            }
        }

        /**
         * Find a valid child from a pool of child candidates.
         * If none are found, go to the template pool's fallback and try again.
         */
        private void findAndTestChildCandidates(Holder<StructureTemplatePool> entry, MutableObject<List<ResourceKey<StructureTemplatePool>>> checkedPools, PoolElementStructurePiece parentPiece, JigsawBlockInfo anchorJigsawInfo, BoxOctree octree, int k, int depth, boolean useExpansionHack, LevelHeightAccessor world, boolean firstIteration, PoolAliasLookup aliasLookup, LiquidSettings liquidSettings) {
            List<StructurePoolElement> childCandidates = this.getPoolElements(entry.unwrapKey().orElse(Pools.EMPTY), checkedPools, depth, firstIteration);

            if (childCandidates.isEmpty()) return;
            boolean foundChild = findValidChildPiece(childCandidates, parentPiece, anchorJigsawInfo, octree, k, depth, useExpansionHack, world, aliasLookup, liquidSettings);
            if (!foundChild) {
                findAndTestChildCandidates(entry.value().getFallback(), checkedPools, parentPiece, anchorJigsawInfo, octree, k, depth, useExpansionHack, world, false, aliasLookup, liquidSettings);
            }
        }

        private List<StructurePoolElement> getPoolElements(ResourceKey<StructureTemplatePool> poolKey, MutableObject<List<ResourceKey<StructureTemplatePool>>> checkedPools, int depth, boolean firstIteration) {
            // No point grabbing the pool if it's the empty pool
            if (poolKey == Pools.EMPTY) return List.of();

            if (Lithostitched.breaksSeedParity() || !this.vanilla) {
                // If we've already iterated over this pool, don't iterate over it again to prevent infinite looping
                if (checkedPools.get().contains(poolKey)) {
                    StringBuilder stringBuilder = new StringBuilder();
                    for (ResourceKey<StructureTemplatePool> checkedPoolKey : checkedPools.get()) {
                        stringBuilder.append(checkedPoolKey.identifier()).append(" -> ");
                    }
                    stringBuilder.append(poolKey.identifier());

                    Lithostitched.debug("Template pool fallback chain found: {}", stringBuilder);
                    return List.of();
                }

                checkedPools.get().add(poolKey);

                // Get pool to get the elements, start with fallback pool if at max size
                Holder<StructureTemplatePool> pool = this.registry.get(poolKey).orElseThrow();

                // Skip straight to fallback if on max depth
                if (depth == this.maxSize && firstIteration) {
                    pool = pool.value().getFallback();
                }

                return ((StructurePoolAccess)pool.value()).getLithostitchedTemplates().shuffle(random);
            }

            if (!firstIteration) return List.of();

            // Get pool to get the elements, start with fallback pool if at max size
            Holder<StructureTemplatePool> pool = this.registry.get(poolKey).orElseThrow();
            Holder<StructureTemplatePool> fallback = pool.value().getFallback();

            List<StructurePoolElement> elements = new ArrayList<>();

            if (depth != this.maxSize) {
                elements.addAll(pool.value().getShuffledTemplates(this.random));
            }

            elements.addAll(fallback.value().getShuffledTemplates(this.random));

            return elements;
        }

        /**
         * Iterate through list of child candidate pieces to find a valid one to use.
         */
        @SuppressWarnings("deprecation")
        private boolean findValidChildPiece(List<StructurePoolElement> elements, PoolElementStructurePiece sourcePiece, JigsawBlockInfo sourceJigsaw, BoxOctree octree, int sourceJigsawBaseHeight, int depth, boolean useExpansionHack, LevelHeightAccessor world, PoolAliasLookup aliasLookup, LiquidSettings liquidSettings) {
            BlockPos anchorPos = sourceJigsaw.pos();
            BlockPos candidateConnectorPos = adjustJigsawPos(sourceJigsaw);
            int parentMinY = sourcePiece.getBoundingBox().minY();
            int sourceJigsawLocalY = anchorPos.getY() - parentMinY;
            Projection parentProjection = sourcePiece.getElement().getProjection();
            boolean parentRigid = parentProjection == Projection.RIGID;

            for (StructurePoolElement targetElement : elements) {
                if (targetElement == EmptyPoolElement.INSTANCE) {
                    return true;
                }

                DelegatingConfig config = new DelegatingConfig(targetElement);
                boolean isDelegating = false;
                if (targetElement instanceof DelegatingPoolElement delegating) {
                    config = delegating.config();
                    isDelegating = true;
                    if (config.shouldCancelPlacement(context, candidateConnectorPos, depth, this.groupCounts.getOrDefault(config.getName(), 0))) {
                        continue;
                    }
                }

                for (Rotation rotation : Rotation.getShuffled(this.random)) {
                    List<JigsawBlockInfo> targetJigsaws = targetElement.getShuffledJigsawBlocks(this.structureTemplateManager, BlockPos.ZERO, rotation, this.random);
                    BoundingBox connectorBoundingBox = targetElement.getBoundingBox(this.structureTemplateManager, BlockPos.ZERO, rotation);

                    // Expansion hack
                    int expandTo;
                    if (useExpansionHack && connectorBoundingBox.getYSpan() <= 16) {
                        expandTo = targetJigsaws.stream().mapToInt((jigsawInfo) -> {
                            if (!connectorBoundingBox.isInside(adjustJigsawPos(jigsawInfo))) {
                                return 0;
                            } else {
                                // This is technically bugged behavior, fallback chains need to be taken into account.
                                // This should never matter though.
                                ResourceKey<StructureTemplatePool> childPoolName = aliasLookup.lookup(jigsawInfo.pool());
                                Optional<? extends Holder<StructureTemplatePool>> childPool = this.registry.get(childPoolName);
                                Optional<Holder<StructureTemplatePool>> childFallbackPool = childPool.map(entry -> entry.value().getFallback());
                                int childPoolSize = childPool.map(entry -> entry.value().getMaxSize(this.structureTemplateManager)).orElse(0);
                                int childFallbackSize = childFallbackPool.map(entry -> entry.value().getMaxSize(this.structureTemplateManager)).orElse(0);
                                return Math.max(childPoolSize, childFallbackSize);
                            }
                        }).max().orElse(0);
                    } else {
                        expandTo = 0;
                    }

                    // Find valid jigsaw block to attach
                    for (JigsawBlockInfo targetJigsaw : targetJigsaws) {
                        if (JigsawBlock.canAttach(sourceJigsaw, targetJigsaw)) {
                            BlockPos targetJigsawLocalPos = targetJigsaw.pos();
                            BlockPos rawTargetBoxPos = candidateConnectorPos.subtract(targetJigsawLocalPos);
                            BoundingBox rawTargetBB = targetElement.getBoundingBox(this.structureTemplateManager, rawTargetBoxPos, rotation);
                            int rawTargetY = rawTargetBB.minY();
                            Projection targetProjection = targetElement.getProjection();
                            boolean targetRigid = targetProjection == Projection.RIGID;
                            int targetJigsawLocalY = targetJigsawLocalPos.getY();
                            int deltaY = sourceJigsawLocalY - targetJigsawLocalY + JigsawBlock.getFrontFacing(sourceJigsaw.state()).getStepY();
                            int targetBoxY;
                            if (parentRigid && targetRigid) {
                                targetBoxY = parentMinY + deltaY;
                            } else {
                                if (sourceJigsawBaseHeight == -1) {
                                    sourceJigsawBaseHeight = this.chunkGenerator.getFirstFreeHeight(anchorPos.getX(), anchorPos.getZ(), config.terrainMatchingHeightmap(), world, context.randomState());
                                }

                                targetBoxY = sourceJigsawBaseHeight - targetJigsawLocalY;
                            }

                            int yOffset = targetBoxY - rawTargetY;
                            BoundingBox targetBB = rawTargetBB.moved(0, yOffset, 0);
                            BlockPos targetBoxPosition = rawTargetBoxPos.offset(0, yOffset, 0);
	                        
	                        if (expandTo > 0) {
		                        int newSize = Math.max(expandTo + 1, targetBB.maxY() - targetBB.minY());
		                        targetBB.encapsulate(new BlockPos(targetBB.minX(), targetBB.minY() + newSize, targetBB.minZ()));
	                        }


                            if (config.allowBoundingBoxCollisions() || octree.withinBoundsButNotIntersectingChildren(AABB.of(targetBB).deflate(0.25))) {
                                // At this point the piece is ready to be placed
                                if (isDelegating) {
                                    this.groupCounts.put(config.getName(), this.groupCounts.getOrDefault(config.getName(), 0) + 1);
                                }

                                if (!config.otherPiecesCanIntersect()) {
                                    octree.addBox(AABB.of(targetBB));
                                }
								
								int sourceGroundLevelDelta = sourcePiece.getGroundLevelDelta();
	                            int targetGroundLevelDelta;
	                            if (targetRigid) {
		                            targetGroundLevelDelta = sourceGroundLevelDelta - deltaY;
	                            } else {
		                            targetGroundLevelDelta = targetElement.getGroundLevelDelta();
	                            }

                                PoolElementStructurePiece targetPiece = new PoolElementStructurePiece(this.structureTemplateManager, targetElement, targetBoxPosition, targetGroundLevelDelta, rotation, targetBB, liquidSettings);
	                            
	                            if (targetElement.getCornerConstraint().isEmpty() || targetElement.getCornerConstraint().get().test(targetBB, context.randomState())) {
		                            int junctionY;
		                            if (parentRigid) {
			                            junctionY = parentMinY + sourceJigsawLocalY;
		                            } else if (targetRigid) {
			                            junctionY = targetBoxY + targetJigsawLocalY;
		                            } else {
			                            if (sourceJigsawBaseHeight == 1) {
				                            sourceJigsawBaseHeight = this.chunkGenerator.getFirstFreeHeight(anchorPos.getX(), anchorPos.getZ(), config.terrainMatchingHeightmap(), world, context.randomState());
			                            }
			                            
			                            junctionY = sourceJigsawBaseHeight + deltaY / 2;
		                            }
		                            
		                            sourcePiece.addJunction(
			                            new JigsawJunction(
				                            candidateConnectorPos.getX(),
				                            junctionY - sourceJigsawLocalY + sourceGroundLevelDelta,
				                            candidateConnectorPos.getZ(),
				                            deltaY,
				                            targetProjection
			                            )
		                            );
		                            targetPiece.addJunction(
			                            new JigsawJunction(
				                            anchorPos.getX(),
				                            junctionY - targetJigsawLocalY + targetGroundLevelDelta,
				                            anchorPos.getZ(),
				                            -deltaY,
				                            parentProjection
			                            )
		                            );
		                            
		                            this.piecesToPlace.add(targetPiece);
		                            if (depth + 1 <= this.maxSize) {
			                            PieceState pieceState = new PieceState(targetPiece, octree, depth + 1);
			                            this.pieces.add(pieceState, sourceJigsaw.placementPriority());
		                            }
		                            return true;
	                            }
                            }
                        }
                    }
                }
            }
            return false;
        }

        private Holder<StructureTemplatePool> getTemplatePoolHolder(ResourceKey<StructureTemplatePool> key, BlockPos pos) {
            Optional<? extends Holder<StructureTemplatePool>> optional = this.registry.get(key);
            if (optional.isEmpty()) {
                Lithostitched.LOGGER.warn("Couldn't find template pool reference: {} (Jigsaw block location: {})", key.identifier(), pos.toShortString());
            } else {
                Holder<StructureTemplatePool> regularPool = optional.get();
                if ((regularPool.value()).size() == 0) {
                    if (!regularPool.is(Pools.EMPTY)) {
                        Lithostitched.LOGGER.warn("Referenced template pool is empty: {} (Jigsaw block location: {})", key.identifier(), pos.toShortString());
                    }
                } else {
                    return regularPool;
                }
            }
            return null;
        }

        private static BlockPos adjustJigsawPos(JigsawBlockInfo jigsawInfo) {
            return jigsawInfo.pos().relative(JigsawBlock.getFrontFacing(jigsawInfo.state()));
        }
    }

    private record PieceState(PoolElementStructurePiece piece, BoxOctree octree, int currentSize) {}
}