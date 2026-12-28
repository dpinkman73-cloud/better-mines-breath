package breath;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v1.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.World;
import net.fabricmc.fabric.api.object.builder.v1.block.FabricBlockSettings;
import net.fabricmc.fabric.api.tool.attribute.v1.FabricToolTags;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.mob.SilverfishEntity;
import net.minecraft.item.SpawnEggItem;
import net.minecraft.block.Block;
import net.minecraft.block.Material;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.util.Identifier;
import net.minecraft.util.registry.Registry;

public class BreathMod implements ModInitializer {
    public static final Block FLESH = new FleshBlock(FabricBlockSettings.of(Material.SOIL)
            .strength(0.8f).sounds(BlockSoundGroup.SLIME).velocityMultiplier(0.7f));
    public static final Block STONE_FLESH = new StoneFleshBlock(FabricBlockSettings.of(Material.STONE)
            .breakByTool(FabricToolTags.PICKAXES).strength(1.5f, 6.0f).sounds(BlockSoundGroup.STONE));

    public static final Block HEART = new HeartBlock(FabricBlockSettings.of(Material.SOIL)
            .breakByTool(FabricToolTags.PICKAXES).strength(5.0f).sounds(BlockSoundGroup.SLIME)
            .nonOpaque().luminance(s -> 7));
    public static final EntityType<ParasiteEntity> PARASITE = Registry.register(Registry.ENTITY_TYPE,
            new Identifier("breath", "parasite"),
            FabricEntityTypeBuilder.<ParasiteEntity>create(SpawnGroup.MONSTER, ParasiteEntity::new)
                    .dimensions(EntityDimensions.fixed(0.4f, 0.3f)).build());

    @Override
    public void onInitialize() {
        register("flesh", FLESH);
        register("stone_flesh", STONE_FLESH);
        register("heart", HEART);
        FabricDefaultAttributeRegistry.register(PARASITE, SilverfishEntity.createSilverfishAttributes());
        Registry.register(Registry.ITEM, new Identifier("breath", "parasite_spawn_egg"),
                new SpawnEggItem(PARASITE, 0x6b1a20, 0xc97a70, new Item.Settings().group(ItemGroup.MISC)));

        CommandRegistrationCallback.EVENT.register((dispatcher, dedicated) -> dispatcher.register(
                CommandManager.literal("breath").requires(s -> s.hasPermissionLevel(2)).executes(c -> {
                    ServerWorld world = c.getSource().getMinecraftServer().getOverworld();
                    mine(world).build(world, c.getSource().getPlayer());
                    return 1;
                }).then(CommandManager.literal("stop").executes(c -> {
                    mine(c.getSource().getMinecraftServer().getOverworld()).stop();
                    return 1;
                }))));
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
        Registry.register(Registry.ITEM, id, new BlockItem(block, new Item.Settings().group(ItemGroup.BUILDING_BLOCKS)));
    }
}
