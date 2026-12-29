package breath;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BarrelBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.property.Properties;
import net.minecraft.text.LiteralText;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.PersistentState;
import net.minecraft.world.World;

public class Mine extends PersistentState {
    static final String KEY = "breath_mine";
    // TUNNEL: конец лаза, END: конец зала Сердца
    static final int TUNNEL = 150, END = 168, HEART_Z = 163, Y0 = 60;
    boolean active, guest;
    int ox, oz, closed = -1, stage;

    public Mine() { super(KEY); }

       @Override
    public void fromTag(NbtCompound t) {

        active = t.getBoolean("active");
        guest = t.getBoolean("guest");
        ox = t.getInt("ox");
        oz = t.getInt("oz");
        closed = t.getInt("closed");
    }

    @Override
    public NbtCompound writeNbt(NbtCompound t) {
        t.putBoolean("active", active);
        t.putBoolean("guest", guest);
        t.putInt("ox", ox);
        t.putInt("oz", oz);
        t.putInt("closed", closed);
        return t;
    }

    static int half(int z) { return z <= 14 ? 3 : z <= 80 ? 2 : z <= 120 ? 1 : z <= TUNNEL ? 0 : 4; }
    static int height(int z) { return z <= 14 ? 5 : z <= 80 ? 4 : z <= 120 ? 3 : z <= TUNNEL ? 2 : 5; }
    static int floor(int z) { return Y0 - Math.max(0, Math.min(z, TUNNEL) - 14) / 3; }
    // потолок учитывает ступеньку вниз, иначе в узком лазе не пройти
    static int top(int z) { return floor(Math.max(0, z - 1)) + height(z); }

    private BlockPos at(int x, int y, int z) { return new BlockPos(ox + x, y, oz + z); }

    private BlockState wall(ServerWorld w, int z) {
        float r = w.random.nextFloat();
        if (z > 130) return (r < 0.7f ? BreathMod.FLESH : BreathMod.STONE_FLESH).getDefaultState();
        if (z > 80 && r < 0.08f) return BreathMod.STONE_FLESH.getDefaultState();
        if (z > 14 && r > 0.97f) return Blocks.IRON_ORE.getDefaultState();
        return Blocks.STONE.getDefaultState();
    }

    void build(ServerWorld w, ServerPlayerEntity p) {
        ox = p.getBlockPos().getX();
        oz = p.getBlockPos().getZ();
        closed = -1;
        stage = 0;
        active = true;
        guest = false;
        for (int z = -3; z <= END + 3; z++) {
            int c = Math.max(0, Math.min(END, z));
            int f = floor(c), hw = half(c), t = top(c);
            for (int x = -6; x <= 6; x++) {
                for (int y = f - 3; y <= t + 3; y++) {
                    boolean air = z >= 0 && z <= END && Math.abs(x) <= hw && y >= f && y < t;
                    w.setBlockState(at(x, y, z), air ? Blocks.AIR.getDefaultState() : wall(w, c), 2);
                }
            }
            if (z > 0 && z <= 80 && z % 7 == 0) {
                w.setBlockState(at(-hw, f, z), Blocks.TORCH.getDefaultState());
            }
        }

        int hall = floor(END);
        sign(w, at(1, Y0, 12), "Назад", "дороги нет");
        sign(w, at(0, hall, HEART_Z - 4), "Ударь.", "Или коснись.");
        w.setBlockState(at(0, hall, HEART_Z), BreathMod.FLESH.getDefaultState());
        w.setBlockState(at(0, hall + 1, HEART_Z), BreathMod.HEART.getDefaultState());

        barrel(w, at(-3, Y0, 5), note("Бригадир", "Жила богатая. Идём все."),
                new ItemStack(Items.IRON_PICKAXE), new ItemStack(Items.BREAD, 16), new ItemStack(Items.TORCH, 32));
        barrel(w, at(2, floor(50), 50), note("Саня", "Ночью кто-то дышал. Думал, что Петрович."),
                new ItemStack(Items.SKELETON_SKULL), new ItemStack(Items.GOLD_INGOT, 3));
        barrel(w, at(1, floor(105), 105), note("Петрович", "Прохода, по которому мы пришли, нет."),
                new ItemStack(Items.SKELETON_SKULL), new ItemStack(Items.DIAMOND, 2));
        barrel(w, at(1, floor(125), 125), note("???", "Не ломай красное. А если укусило, ешь золотое яблоко."),
                new ItemStack(Items.SKELETON_SKULL), new ItemStack(Items.GOLDEN_APPLE));
        barrel(w, at(1, floor(145), 145), note("Саня", "Оно показывает мне дом. Не верь."),
                new ItemStack(Items.SKELETON_SKULL));
        // последняя записка подписана ником самого игрока
        barrel(w, at(-3, hall, 154), note(p.getName().getString(), "День 1."));

        p.setSpawnPoint(World.OVERWORLD, at(0, Y0, 2), 0f, true, false);
        p.teleport(w, ox + 0.5, Y0, oz + 2.5, 0f, 0f);
        markDirty();
    }

    private void sign(ServerWorld w, BlockPos pos, String first, String second) {
        w.setBlockState(pos, Blocks.OAK_SIGN.getDefaultState().with(Properties.ROTATION, 8));
        BlockEntity be = w.getBlockEntity(pos);
        if (be instanceof SignBlockEntity) {
            ((SignBlockEntity) be).setTextOnRow(1, new LiteralText(first));
            ((SignBlockEntity) be).setTextOnRow(2, new LiteralText(second));
        }
    }

    private static ItemStack note(String author, String text) {
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        NbtList pages = new NbtList();
        pages.add(NbtString.of(Text.Serializer.toJson(new LiteralText(text))));
        book.putSubTag("title", NbtString.of("Записка"));
        book.putSubTag("author", NbtString.of(author));
        book.putSubTag("pages", pages);
        return book;
    }

    private void barrel(ServerWorld w, BlockPos pos, ItemStack... items) {
        w.setBlockState(pos, Blocks.BARREL.getDefaultState());
        BlockEntity be = w.getBlockEntity(pos);
        if (be instanceof BarrelBlockEntity) {
            for (int i = 0; i < items.length; i++) ((BarrelBlockEntity) be).setStack(i, items[i]);
        }
    }

    // Заполняет срез прохода от краёв к центру
    private void fill(ServerWorld w, int z, int minRing) {
        int f = floor(z), hw = half(z), h = top(z) - f;
        for (int x = -hw; x <= hw; x++) {
            for (int y = 0; y < h; y++) {
                int ring = Math.min(hw - Math.abs(x), Math.min(y, h - 1 - y));
                BlockState s = w.getBlockState(at(x, f + y, z));
                if (ring <= minRing && (s.isAir() || s.isOf(Blocks.TORCH))) {
                    w.setBlockState(at(x, f + y, z), BreathMod.STONE_FLESH.getDefaultState());
                }
            }
        }
    }

    // Игрок умер и очнулся в лагере: открываем проход заново
    private void reopen(ServerWorld w) {
        for (int z = 16; z <= closed + 1; z++) {
            for (int x = -half(z); x <= half(z); x++) {
                for (int y = floor(z); y < top(z); y++) {
                    BlockState s = w.getBlockState(at(x, y, z));
                    if (s.isOf(BreathMod.STONE_FLESH) || s.isOf(BreathMod.FLESH)) {
                        w.setBlockState(at(x, y, z), Blocks.AIR.getDefaultState());
                    }
                }
            }
        }
        closed = -1;
        stage = 0;
        markDirty();
    }

    private boolean inside(ServerPlayerEntity p) {
        int x = p.getBlockPos().getX() - ox, z = p.getBlockPos().getZ() - oz;
        return !p.isSpectator() && !p.isCreative() && Math.abs(x) <= 6 && z >= -3 && z <= END + 3;
    }

    void tick(ServerWorld w) {
        if (w.getTime() % 10 != 0) return;
        if (guest) haunt(w);
        if (!active) return;
        int back = Integer.MAX_VALUE, front = -1;
        for (ServerPlayerEntity p : w.getPlayers()) {
            if (!inside(p)) continue;
            int z = p.getBlockPos().getZ() - oz;
            back = Math.min(back, z);
            front = Math.max(front, z);
        }
        if (back == Integer.MAX_VALUE) return;
        if (closed >= 16 && back <= 14) reopen(w);

        for (ServerPlayerEntity p : w.getPlayers()) {
            if (!inside(p)) continue;
            int z = p.getBlockPos().getZ() - oz;
            if (closed >= 0 && z <= closed + 3) {
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.WITHER, 60, 0));
            }
            if (z > 80 && w.random.nextInt(30) == 0) {
                w.playSound(null, p.getBlockPos(), SoundEvents.ENTITY_RAVAGER_AMBIENT, SoundCategory.AMBIENT, 0.3f, 0.5f);
            }
        }
        // Сердцебиение: два удара раз в две секунды
        if (front > 110 && w.getTime() % 40 < 20) {
            w.playSound(null, at(0, floor(END) + 1, HEART_Z), SoundEvents.BLOCK_NOTE_BLOCK_BASEDRUM,
                    SoundCategory.BLOCKS, 4f, 0.5f);
        }

        // Старые дыры зарастают снова
        for (int z = Math.max(16, closed - 3); z <= closed && z < back; z++) fill(w, z, 9);

        // Проход зарастает в 10 блоках за спиной, зал не трогаем
        int next = Math.max(16, closed + 1);
        if (next <= Math.min(back - 10, TUNNEL)) {
            fill(w, next, stage);
            w.playSound(null, at(0, floor(next), next), SoundEvents.ENTITY_SLIME_SQUISH, SoundCategory.BLOCKS, 1.5f, 0.5f);
            if (++stage > 2) {
                stage = 0;
                closed = next;
                markDirty();
            }
        }
    }

    // destroyed: Сердце разбито; иначе его коснулись
    void finish(ServerWorld w, ServerPlayerEntity player, boolean destroyed) {
        if (!active) return;
        active = false;
        guest = !destroyed;
        markDirty();
        if (destroyed) petrify(w);
        int y = w.getChunk(ox >> 4, oz >> 4)
                .sampleHeightmap(Heightmap.Type.MOTION_BLOCKING, ox & 15, oz & 15) + 1;
        for (ServerPlayerEntity p : w.getPlayers()) {
            if (p != player && !inside(p)) continue;
            if (destroyed) p.removeScoreboardTag(ParasiteEntity.TAG);
            p.setSpawnPoint(World.OVERWORLD, new BlockPos(ox, y, oz), 0f, true, false);
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 100, 0));
            p.teleport(w, ox + 0.5, y, oz + 0.5, 0f, 0f);
            p.sendMessage(new LiteralText(destroyed ? "Шахта мертва. Кажется." : "Ты дома. Оно тоже."), false);
        }
    }

    // Стены каменеют
    private void petrify(ServerWorld w) {
        for (int z = -3; z <= END + 3; z++) {
            int c = Math.max(0, Math.min(END, z));
            for (int x = -6; x <= 6; x++) {
                for (int y = floor(c) - 3; y <= top(c) + 3; y++) {
                    BlockState s = w.getBlockState(at(x, y, z));
                    if (s.isOf(BreathMod.FLESH) || s.isOf(BreathMod.STONE_FLESH)) {
                        w.setBlockState(at(x, y, z), Blocks.STONE.getDefaultState(), 2);
                    }
                }
            }
        }
    }

    // Вторая концовка: изредка кто-то дышит за спиной (в среднем раз в 3 минуты)
    private void haunt(ServerWorld w) {
        for (ServerPlayerEntity p : w.getPlayers()) {
            if (w.random.nextInt(360) != 0) continue;
            BlockPos behind = p.getBlockPos().offset(p.getHorizontalFacing().getOpposite(), 4);
            w.playSound(null, behind, SoundEvents.ENTITY_RAVAGER_AMBIENT, SoundCategory.AMBIENT, 0.6f, 0.5f);
            if (w.random.nextInt(3) == 0) p.sendMessage(new LiteralText("Стена вздохнула"), true);
        }
    }

    void stop() {
        active = false;
        guest = false;
        markDirty();
    }
}
