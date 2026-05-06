package nl.gebruiker.oopsallflowers;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

public class PlantBlockPlacementHandler {
    private static final int UPDATE_FLAGS = 3;

    private static final List<TagKey<Block>> FALLBACK_PLANT_TAGS = List.of(
            blockTag("flowers"),
            blockTag("small_flowers"),
            blockTag("tall_flowers"),
            blockTag("saplings"),
            blockTag("mushrooms")
    );

    @SubscribeEvent
    public void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        ItemStack stack = event.getItemStack();
        if (!(stack.getItem() instanceof BlockItem blockItem)) {
            return;
        }

        Level level = event.getLevel();
        BlockPos rootPos = normalizePlantRoot(level, event.getPos());
        BlockState rootState = level.getBlockState(rootPos);
        PlantRules rules = PlantRules.current();
        if (!isReplaceablePlant(level, rootPos, rootState, rules)) {
            return;
        }

        event.setCanceled(true);
        if (level.isClientSide()) {
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }

        InteractionResult result = placeBlockOverPlant(level, event.getEntity(), event.getHand(), stack, blockItem, rootPos, event.getFace());
        event.setCancellationResult(result);
    }

    private static InteractionResult placeBlockOverPlant(Level level, Player player, InteractionHand hand, ItemStack stack, BlockItem blockItem, BlockPos rootPos, Direction clickedFace) {
        Direction face = clickedFace == null ? Direction.UP : clickedFace;
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(rootPos), face, rootPos, false);
        BlockPlaceContext context = new PlantReplaceBlockPlaceContext(level, player, hand, stack, hit);
        BlockPlaceContext placementContext = blockItem.updatePlacementContext(context);
        if (placementContext == null || !placementContext.getClickedPos().equals(rootPos)) {
            debugFailure(rootPos, "block item did not produce a placement context for the plant position");
            return InteractionResult.FAIL;
        }

        Block block = blockItem.getBlock();
        if (!block.isEnabled(level.enabledFeatures())) {
            debugFailure(rootPos, "held block is not enabled by the current feature flags");
            return InteractionResult.FAIL;
        }

        BlockState placementState = block.getStateForPlacement(placementContext);
        if (placementState == null) {
            debugFailure(rootPos, "held block has no valid placement state at the plant position");
            return InteractionResult.FAIL;
        }

        CollisionContext collisionContext = CollisionContext.of(player);
        if (!placementState.canSurvive(level, rootPos) || !level.isUnobstructed(placementState, rootPos, collisionContext)) {
            debugFailure(rootPos, "held block cannot safely survive or fit at the plant position");
            return InteractionResult.FAIL;
        }

        Map<BlockPos, BlockState> oldStates = collectOldPlantStates(level, rootPos);
        oldStates.keySet().stream()
                .sorted((first, second) -> Integer.compare(second.getY(), first.getY()))
                .forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), UPDATE_FLAGS));

        InteractionResult result = blockItem.place(placementContext);
        if (!result.consumesAction()) {
            restoreOldStates(level, oldStates);
            debugFailure(rootPos, "block placement failed after plant removal; restored old plant state");
            return InteractionResult.FAIL;
        }

        playPlaceSoundForPlacer(level, player, rootPos);
        return result;
    }

    private static void playPlaceSoundForPlacer(Level level, Player player, BlockPos pos) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }

        BlockState placedState = level.getBlockState(pos);
        SoundType soundType = placedState.getSoundType(level, pos, player);
        serverPlayer.connection.send(new ClientboundSoundPacket(
                BuiltInRegistries.SOUND_EVENT.wrapAsHolder(soundType.getPlaceSound()),
                SoundSource.BLOCKS,
                pos.getX() + 0.5D,
                pos.getY() + 0.5D,
                pos.getZ() + 0.5D,
                (soundType.getVolume() + 1.0F) / 2.0F,
                soundType.getPitch() * 0.8F,
                level.getRandom().nextLong()
        ));
    }

    private static void restoreOldStates(Level level, Map<BlockPos, BlockState> oldStates) {
        oldStates.entrySet().stream()
                .sorted(Map.Entry.comparingByKey((first, second) -> Integer.compare(first.getY(), second.getY())))
                .forEach(entry -> level.setBlock(entry.getKey(), entry.getValue(), UPDATE_FLAGS));
    }

    private static Map<BlockPos, BlockState> collectOldPlantStates(Level level, BlockPos root) {
        LinkedHashSet<BlockPos> positions = new LinkedHashSet<>();
        BlockState state = level.getBlockState(root);
        if (state.hasProperty(DoublePlantBlock.HALF)) {
            BlockPos lowerPos = state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER ? root.below() : root;
            positions.add(lowerPos.immutable());
            BlockPos upperPos = lowerPos.above();
            BlockState upperState = level.getBlockState(upperPos);
            if (upperState.is(state.getBlock()) && upperState.hasProperty(DoublePlantBlock.HALF) && upperState.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER) {
                positions.add(upperPos.immutable());
            }
            return statesFor(level, positions);
        }

        if (state.is(Blocks.BIG_DRIPLEAF_STEM)) {
            BlockPos cursor = root;
            for (int checked = 0; checked < 16 && level.getBlockState(cursor).is(Blocks.BIG_DRIPLEAF_STEM); checked++) {
                positions.add(cursor.immutable());
                cursor = cursor.above();
            }
            if (level.getBlockState(cursor).is(Blocks.BIG_DRIPLEAF)) {
                positions.add(cursor.immutable());
            }
            return statesFor(level, positions);
        }

        if (state.is(Blocks.BIG_DRIPLEAF)) {
            positions.add(root.immutable());
            return statesFor(level, positions);
        }

        positions.add(root.immutable());
        return statesFor(level, positions);
    }

    private static Map<BlockPos, BlockState> statesFor(Level level, Set<BlockPos> positions) {
        Map<BlockPos, BlockState> states = new HashMap<>();
        for (BlockPos pos : positions) {
            states.put(pos, level.getBlockState(pos));
        }
        return states;
    }

    private static BlockPos normalizePlantRoot(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.hasProperty(DoublePlantBlock.HALF) && state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER) {
            return pos.below();
        }

        if (state.is(Blocks.BIG_DRIPLEAF)) {
            BlockPos root = pos;
            if (level.getBlockState(root.below()).is(Blocks.BIG_DRIPLEAF_STEM)) {
                root = root.below();
                while (level.getBlockState(root.below()).is(Blocks.BIG_DRIPLEAF_STEM)) {
                    root = root.below();
                }
            }
            return root;
        }

        if (state.is(Blocks.BIG_DRIPLEAF_STEM)) {
            BlockPos root = pos;
            while (level.getBlockState(root.below()).is(Blocks.BIG_DRIPLEAF_STEM)) {
                root = root.below();
            }
            return root;
        }

        return pos;
    }

    private static boolean isReplaceablePlant(Level level, BlockPos root, BlockState state, PlantRules rules) {
        if (state.isAir() || state.is(Blocks.GRASS_BLOCK) || hasBlockEntity(level, root, state)) {
            return false;
        }

        BlockState representativeState = representativeState(level, root, state);
        if (isUnsafePlantBlock(representativeState)) {
            return false;
        }

        Identifier id = BuiltInRegistries.BLOCK.getKey(representativeState.getBlock());
        if (!rules.allowsNamespace(id)) {
            return false;
        }

        if (rules.replaceablePlantIds().contains(id)) {
            return true;
        }

        return rules.allowTagFallback() && FALLBACK_PLANT_TAGS.stream().anyMatch(representativeState::is);
    }

    private static BlockState representativeState(Level level, BlockPos root, BlockState state) {
        if (state.is(Blocks.BIG_DRIPLEAF_STEM)) {
            BlockPos cursor = root;
            for (int checked = 0; checked < 16 && level.getBlockState(cursor).is(Blocks.BIG_DRIPLEAF_STEM); checked++) {
                cursor = cursor.above();
            }
            BlockState top = level.getBlockState(cursor);
            if (top.is(Blocks.BIG_DRIPLEAF)) {
                return top;
            }
        }
        return state;
    }

    private static boolean isUnsafePlantBlock(BlockState state) {
        Block block = state.getBlock();
        return state.isAir()
                || state.is(Blocks.GRASS_BLOCK)
                || block instanceof CropBlock
                || block instanceof StemBlock
                || block instanceof AttachedStemBlock
                || block instanceof NetherWartBlock
                || block instanceof CocoaBlock
                || block instanceof EntityBlock;
    }

    private static boolean hasBlockEntity(Level level, BlockPos pos, BlockState state) {
        return state.getBlock() instanceof EntityBlock || level.getBlockEntity(pos) != null;
    }

    private static Optional<Identifier> parseId(String configuredId) {
        try {
            return Optional.of(Identifier.parse(configuredId));
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
    }

    private static TagKey<Block> blockTag(String path) {
        return TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("minecraft", path));
    }

    private static void debugFailure(BlockPos pos, String reason) {
        OopsAllFlowers.LOGGER.debug("Plant block placement failed at {}: {}", pos, reason);
    }

    private static final class PlantReplaceBlockPlaceContext extends BlockPlaceContext {
        private PlantReplaceBlockPlaceContext(Level level, Player player, InteractionHand hand, ItemStack itemStack, BlockHitResult hitResult) {
            super(level, player, hand, itemStack, hitResult);
            this.replaceClicked = true;
        }
    }

    private record PlantRules(Set<Identifier> replaceablePlantIds, boolean allowTagFallback, boolean allowModdedPlants) {
        private static PlantRules current() {
            boolean allowModded = OopsAllFlowersConfig.ALLOW_MODDED_PLANTS.getAsBoolean();
            Set<Identifier> replaceableIds = new HashSet<>();
            for (String configuredId : OopsAllFlowersConfig.REPLACEABLE_PLANTS.get()) {
                parseId(configuredId)
                        .filter(id -> allowsNamespace(id, allowModded))
                        .ifPresent(replaceableIds::add);
            }

            return new PlantRules(Set.copyOf(replaceableIds), OopsAllFlowersConfig.ALLOW_TAG_FALLBACK.getAsBoolean(), allowModded);
        }

        private boolean allowsNamespace(Identifier id) {
            return allowsNamespace(id, this.allowModdedPlants);
        }

        private static boolean allowsNamespace(Identifier id, boolean allowModded) {
            return allowModded || "minecraft".equals(id.getNamespace());
        }
    }
}
