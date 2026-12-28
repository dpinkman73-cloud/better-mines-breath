package breath;

import java.util.Random;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public class FleshBlock extends Block {
    public FleshBlock(Settings settings) {
        super(settings);
    }

    // Рана затягивается: открытая плоть снова покрывается камнем
    @Override
    public void scheduledTick(BlockState state, ServerWorld world, BlockPos pos, Random random) {
        world.setBlockState(pos, BreathMod.STONE_FLESH.getDefaultState());
        world.playSound(null, pos, SoundEvents.ENTITY_SLIME_SQUISH, SoundCategory.BLOCKS, 0.7f, 0.5f);
    }

    // Тихое дыхание рядом с плотью
    @Override
    public void randomDisplayTick(BlockState state, World world, BlockPos pos, Random random) {
        if (random.nextInt(5000) == 0) {
            world.playSound(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    SoundEvents.ENTITY_RAVAGER_AMBIENT, SoundCategory.BLOCKS, 0.2f, 0.5f, false);
        }
    }
}
