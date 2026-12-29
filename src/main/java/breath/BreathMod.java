package breath;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.client.itemgroup.FabricItemGroupBuilder;
import net.fabricmc.fabric.api.command.v1.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.FabricBlockSettings;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.fabricmc.fabric.api.tool.attribute.v1.FabricToolTags;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.Material;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.SilverfishEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.item.SpawnEggItem;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.LiteralText;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.registry.Registry;
import net.minecraft.world.World;

public class BreathMod implements ModInitializer {
    public static final Block FLESH = new FleshBlock(FabricBlockSettings.of(Material.SOIL)
            .strength(0.8f).sounds(BlockSoundGroup.SLIME).velocityMultiplier(0.7f));
    public static final Block STONE_FLESH = new StoneFleshBlock(FabricBlockSettings.of(Material.STONE)
            .breakByTool(FabricToolTags.PICKAXES).strength(1.5f, 6.0f).sounds(BlockSoundGroup.STONE));
    public static final Block HEART = new HeartBlock(FabricBlockSettings.of(Material.SOIL)
            .breakByTool(FabricToolTags.PICKAXES).strength(5.0f).sounds(BlockSoundGroup.SLIME)
            .nonOpaque().luminance(s -> 7));
    public static final Block COCOON = new CocoonBlock(FabricBlockSettings.of(Material.SOIL)
            .strength(0.7f).sounds(BlockSoundGroup.SLIME).nonOpaque().luminance(s -> 3));

    public static final EntityType<ParasiteEntity> PARASITE = Registry.register(Registry.ENTITY_TYPE,
            new Identifier("breath", "parasite"),
            FabricEntityTypeBuilder.<ParasiteEntity>create(SpawnGroup.MONSTER, ParasiteEntity::new)
                    .dimensions(EntityDimensions.fixed(0.4f, 0.3f)).build());
    public static final Item PARASITE_EGG = new SpawnEggItem(PARASITE, 0x6b1a20, 0xc97a70, new Item.Settings());

    public static final ItemGroup GROUP = FabricItemGroupBuilder.create(new Identifier("breath", "main"))
            .icon(() -> new ItemStack(HEART))
            .appendItems(stacks -> {
                stacks.add(new ItemStack(FLESH));
                stacks.add(new ItemStack(STONE_FLESH));
                stacks.add(new ItemStack(HEART));
                stacks.add(new ItemStack(COCOON));
                stacks.add(new ItemStack(PARASITE_EGG));
            })
            .build();

    @Override
    public void onInitialize() {
        register("flesh", FLESH);
        register("stone_flesh", STONE_FLESH);
        register("heart", HEART);
        register("cocoon", COCOON);
        FabricDefaultAttributeRegistry.register(PARASITE, SilverfishEntity.createSilverfishAttributes());
        Registry.register(Registry.ITEM, new Identifier("breath", "parasite_spawn_egg"), PARASITE_EGG);

        CommandRegistrationCallback.EVENT.register((dispatcher, dedicated) -> dispatcher.register(
                CommandManager.literal("breath").requires(s -> s.hasPermissionLevel(2))
                        .executes(c -> {
                            ServerWorld world = c.getSource().getMinecraftServer().getOverworld();
                            mine(world).build(world, c.getSource().getPlayer());
                            return 1;
                        })
                        .then(CommandManager.literal("start")
                                .then(CommandManager.argument("target", EntityArgumentType.player()).executes(c -> {
                                    ServerWorld world = c.getSource().getMinecraftServer().getOverworld();
                                    ServerPlayerEntity target = EntityArgumentType.getPlayer(c, "target");
                                    mine(world).build(world, target);
                                    return 1;
                                })))
                        .then(CommandManager.literal("stop").executes(c -> {
                            mine(c.getSource().getMinecraftServer().getOverworld()).stop();
                            return 1;
                        }))
                        .then(CommandManager.literal("step")
                                .then(CommandManager.argument("target", EntityArgumentType.player()).executes(c -> {
                                    ServerPlayerEntity target = EntityArgumentType.getPlayer(c, "target");
                                    BlockPos behind = target.getBlockPos().offset(target.getHorizontalFacing().getOpposite(), 4);
                                    target.getServerWorld().playSound(null, behind, SoundEvents.BLOCK_STONE_STEP,
                                            SoundCategory.PLAYERS, 0.75f, 0.85f);
                                    return 1;
                                })))
                        .then(CommandManager.literal("torch")
                                .then(CommandManager.argument("target", EntityArgumentType.player()).executes(c -> {
                                    ServerPlayerEntity target = EntityArgumentType.getPlayer(c, "target");
                                    ServerWorld w = target.getServerWorld();
                                    BlockPos origin = target.getBlockPos();
                                    for (BlockPos pos : BlockPos.iterateOutwards(origin, 6, 3, 6)) {
                                        if (w.getBlockState(pos).isOf(Blocks.TORCH) || w.getBlockState(pos).isOf(Blocks.WALL_TORCH)) {
                                            w.setBlockState(pos, Blocks.AIR.getDefaultState(), 2);
                                            w.playSound(null, pos, SoundEvents.BLOCK_FIRE_EXTINGUISH,
                                                    SoundCategory.BLOCKS, 0.65f, 0.8f);
                                            return 1;
                                        }
                                    }
                                    return 0;
                                })))
                        .then(CommandManager.literal("blink")
                                .then(CommandManager.argument("target", EntityArgumentType.player()).executes(c -> {
                                    ServerPlayerEntity target = EntityArgumentType.getPlayer(c, "target");
                                    target.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 50, 0, false, false));
                                    target.getServerWorld().playSound(null, target.getBlockPos(),
                                            SoundEvents.BLOCK_NOTE_BLOCK_BASEDRUM, SoundCategory.BLOCKS, 2.0f, 0.5f);
                                    return 1;
                                })))
                        .then(CommandManager.literal("say")
                                .then(CommandManager.argument("target", EntityArgumentType.player())
                                        .then(CommandManager.argument("text", StringArgumentType.greedyString()).executes(c -> {
                                            ServerPlayerEntity target = EntityArgumentType.getPlayer(c, "target");
                                            String text = StringArgumentType.getString(c, "text");
                                            target.sendMessage(new LiteralText(text), false);
                                            return 1;
                                        }))))));
        ServerTickEvents.END_WORLD_TICK.register(world -> {
            if (world.getRegistryKey() == World.OVERWORLD) mine(world).tick(world);
            ParasiteEntity.tickInfected(world);
        });
    }

    static Mine mine(ServerWorld world) {
        return world.getPersistentStateManager().getOrCreate(Mine::new, Mine.KEY);
    }

    private static void register(String name, Block block) {
        Identifier id = new Identifier("breath", name);
        Registry.register(Registry.BLOCK, id, block);
        Registry.register(Registry.ITEM, id, new BlockItem(block, new Item.Settings()));
    }
}

