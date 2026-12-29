package breath;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BarrelBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.decoration.ArmorStandEntity;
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
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.PersistentState;
import net.minecraft.world.World;

import java.util.UUID;

public class Mine extends PersistentState {
    static final String KEY = "breath_mine";
    static final int SLOT_X = 10000, SLOT_Z = 10000;
    static final int TUNNEL = 450, END = 468, HEART_Z = 463, Y0 = 140;
    static final int[] BRANCH_Z = {110, 240, 370};

    boolean active, guest, echoPending, screamerUsed;
    int ox = SLOT_X, oz = SLOT_Z, closed = -1, stage, builtZ = -4, echoTimer, echoWave;
    int retX, retY = 70, retZ;
    boolean hasReturn;

    UUID stalkerId, stalkerTargetId;
    int stalkerTicks;
    String lastGlitch = "";

    public Mine() { super(KEY); }

    @Override
    public void fromTag(NbtCompound t) {
        active = t.getBoolean("active");
        guest = t.getBoolean("guest");
        echoPending = t.getBoolean("echoPending");
        screamerUsed = t.getBoolean("screamerUsed");
        ox = t.contains("ox") ? t.getInt("ox") : SLOT_X;
        oz = t.contains("oz") ? t.getInt("oz") : SLOT_Z;
        closed = t.getInt("closed");
        stage = t.getInt("stage");
        builtZ = t.contains("builtZ") ? t.getInt("builtZ") : END + 4;
        echoTimer = t.getInt("echoTimer");
        echoWave = t.getInt("echoWave");
        hasReturn = t.getBoolean("hasReturn");
        retX = t.getInt("retX");
        retY = t.contains("retY") ? t.getInt("retY") : 70;
        retZ = t.getInt("retZ");
    }

    @Override
    public NbtCompound writeNbt(NbtCompound t) {
        t.putBoolean("active", active);
        t.putBoolean("guest", guest);
        t.putBoolean("echoPending", echoPending);
        t.putBoolean("screamerUsed", screamerUsed);
        t.putInt("ox", ox);
        t.putInt("oz", oz);
        t.putInt("closed", closed);
        t.putInt("stage", stage);
        t.putInt("builtZ", builtZ);
        t.putInt("echoTimer", echoTimer);
        t.putInt("echoWave", echoWave);
        t.putBoolean("hasReturn", hasReturn);
        t.putInt("retX", retX);
        t.putInt("retY", retY);
        t.putInt("retZ", retZ);
        return t;
    }

    static int half(int z) {
        if (z <= 20) return 3;
        if (z <= 190) return 2;
        if (z <= 340) return 1;
        if (z <= TUNNEL) return 0;
        return 4;
    }

    static int height(int z) {
        if (z <= 20) return 5;
        if (z <= 190) return 4;
        if (z <= 340) return 3;
        if (z <= TUNNEL) return 2;
        return 5;
    }

    static int floor(int z) {
        int drop = Math.max(0, Math.min(z, TUNNEL) - 14) / 4;
        return Math.max(12, Y0 - drop);
    }

    static int top(int z) {
        return floor(Math.max(0, z - 1)) + height(z);
    }

    private BlockPos at(int x, int y, int z) {
        return new BlockPos(ox + x, y, oz + z);
    }

    private BlockState wall(ServerWorld w, int z) {
        float r = w.random.nextFloat();
        if (z > 390) return r < 0.72f ? BreathMod.FLESH.getDefaultState() : StoneFleshBlock.withStage(2);
        if (z > 290 && r < 0.45f) return StoneFleshBlock.withStage(w.random.nextFloat() < 0.65f ? 2 : 1);
        if (z > 180 && r < 0.30f) return StoneFleshBlock.withStage(w.random.nextFloat() < 0.55f ? 1 : 0);
        if (z > 75 && r < 0.14f) return StoneFleshBlock.withStage(0);
        if (z > 20 && r > 0.97f) return Blocks.IRON_ORE.getDefaultState();
        return Blocks.STONE.getDefaultState();
    }

    private boolean isBranch(int z) {
        for (int bz : BRANCH_Z) {
            if (Math.abs(z - bz) <= 2) return true;
        }
        return false;
    }

    private void buildSlice(ServerWorld w, int z, String playerName) {
        int c = Math.max(0, Math.min(END, z));
        int prevC = Math.max(0, c - 1);
        int nextC = Math.min(END, c + 1);
        int f = floor(c), hw = half(c), t = top(c);
        int minY = Math.min(f, Math.min(floor(prevC), floor(nextC))) - 4;
        int maxY = Math.max(t, Math.max(top(prevC), top(nextC))) + 6;
        int sideExtra = (isBranch(c) || isBranch(prevC) || isBranch(nextC)) ? 8 : 0;
        int minX = -7 - sideExtra;
        int maxX = 7 + sideExtra;

        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                boolean insideRange = z >= 0 && z <= END;
                boolean mainAir = insideRange && Math.abs(x) <= hw && y >= f && y < t;
                boolean branchAir = insideRange && isBranch(c) && Math.abs(x) <= hw + 5 && y >= f && y < Math.min(t, f + 3);
                w.setBlockState(at(x, y, z), (mainAir || branchAir) ? Blocks.AIR.getDefaultState() : wall(w, c), 2);
            }
        }

        if (z > 0 && z <= 180 && z % 9 == 0) {
            w.setBlockState(at(-hw, f, z), Blocks.TORCH.getDefaultState());
        }

        if (z == 5) {
            barrel(w, at(-3, f, 5), note("Бригадир", "Жила богатая и тёплая. Идём все."),
                    new ItemStack(Items.IRON_PICKAXE), new ItemStack(Items.BREAD, 16), new ItemStack(Items.TORCH, 32));
        } else if (z == 12) {
            sign(w, at(1, f, 12), "Назад", "дороги нет");
        } else if (z == 110) {
            barrel(w, at(hw + 4, f, 110), note("Саня", "Ночью кто-то дышал. Думал, что Петрович."),
                    new ItemStack(Items.SKELETON_SKULL), new ItemStack(Items.GOLD_INGOT, 3));
            w.setBlockState(at(hw + 3, f, 111), BreathMod.COCOON.getDefaultState(), 2);
        } else if (z == 240) {
            barrel(w, at(-(hw + 4), f, 240), note("Петрович", "Прохода, по которому мы пришли, нет."),
                    new ItemStack(Items.SKELETON_SKULL), new ItemStack(Items.DIAMOND, 2));
            w.setBlockState(at(-(hw + 3), f, 241), BreathMod.COCOON.getDefaultState(), 2);
        } else if (z == 310) {
            barrel(w, at(1, f, 310), note("???", "Не ломай красное. А если укусило, ешь золотое яблоко."),
                    new ItemStack(Items.SKELETON_SKULL), new ItemStack(Items.GOLDEN_APPLE));
        } else if (z == 370) {
            barrel(w, at(hw + 4, f, 370), note("Саня", "Оно показывает мне дом. Не верь."),
                    new ItemStack(Items.SKELETON_SKULL));
            w.setBlockState(at(hw + 3, f, 371), BreathMod.COCOON.getDefaultState(), 2);
        } else if (z == 454) {
            barrel(w, at(-3, f, 454), note(playerName, "День 1."));
        } else if (z == HEART_Z - 4) {
            sign(w, at(0, f, HEART_Z - 4), "Ударь.", "Или коснись.");
        } else if (z == HEART_Z) {
            w.setBlockState(at(0, f, HEART_Z), BreathMod.FLESH.getDefaultState());
            w.setBlockState(at(0, f + 1, HEART_Z), BreathMod.HEART.getDefaultState());
        }
    }

    void build(ServerWorld w, ServerPlayerEntity p) {
        clearStalker(w);
        retX = p.getBlockPos().getX();
        retY = p.getBlockPos().getY();
        retZ = p.getBlockPos().getZ();
        hasReturn = true;

        ox = SLOT_X;
        oz = SLOT_Z;
        closed = -1;
        stage = 0;
        active = true;
        guest = false;
        echoPending = false;
        screamerUsed = false;
        echoTimer = 0;
        echoWave = 0;
        lastGlitch = "";

        String name = p.getName().getString();
        for (int z = -3; z <= 45; z++) {
            buildSlice(w, z, name);
        }
        builtZ = 46;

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

    private void fill(ServerWorld w, int z, int minRing) {
        int f = floor(z), hw = half(z), h = top(z) - f;
        for (int x = -hw; x <= hw; x++) {
            for (int y = 0; y < h; y++) {
                int ring = Math.min(hw - Math.abs(x), Math.min(y, h - 1 - y));
                BlockState s = w.getBlockState(at(x, f + y, z));
                if (ring <= minRing && (s.isAir() || s.isOf(Blocks.TORCH))) {
                    w.setBlockState(at(x, f + y, z), StoneFleshBlock.withStage(Math.min(2, stage)));
                }
            }
        }
    }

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
        return !p.isSpectator() && !p.isCreative() && Math.abs(x) <= 14 && z >= -3 && z <= END + 3;
    }

    private static ItemStack dyedBlack(ItemStack stack) {
        NbtCompound display = stack.getOrCreateSubTag("display");
        display.putInt("color", 0x0b080a);
        return stack;
    }

    private void spawnStalkerBehind(ServerWorld w, ServerPlayerEntity p) {
        clearStalker(w);
        Vec3d look = p.getRotationVec(1.0f);
        Vec3d flat = new Vec3d(look.x, 0, look.z);
        if (flat.lengthSquared() < 0.0001) flat = new Vec3d(0, 0, 1);
        flat = flat.normalize();

        double sx = p.getX() - flat.x * 2.5;
        double sy = p.getY();
        double sz = p.getZ() - flat.z * 2.5;

        ArmorStandEntity stand = new ArmorStandEntity(w, sx, sy, sz);
        stand.setNoGravity(true);
        stand.setSilent(true);
        stand.setInvulnerable(true);
        NbtCompound standTag = new NbtCompound();
        stand.writeCustomDataToNbt(standTag);
        standTag.putBoolean("NoBasePlate", true);
        standTag.putBoolean("ShowArms", true);
        stand.readCustomDataFromNbt(standTag);
        stand.yaw = p.yaw;
        stand.headYaw = p.yaw;

        ItemStack head = new ItemStack(Items.PLAYER_HEAD);
        head.putSubTag("SkullOwner", NbtString.of(p.getName().getString()));
        stand.equipStack(EquipmentSlot.HEAD, head);
        stand.equipStack(EquipmentSlot.CHEST, dyedBlack(new ItemStack(Items.LEATHER_CHESTPLATE)));
        stand.equipStack(EquipmentSlot.LEGS, dyedBlack(new ItemStack(Items.LEATHER_LEGGINGS)));
        stand.equipStack(EquipmentSlot.FEET, dyedBlack(new ItemStack(Items.LEATHER_BOOTS)));

        w.spawnEntity(stand);
        stalkerId = stand.getUuid();
        stalkerTargetId = p.getUuid();
        stalkerTicks = 160;
        screamerUsed = true;
        markDirty();
    }

    private void clearStalker(ServerWorld w) {
        if (stalkerId != null) {
            Entity e = w.getEntity(stalkerId);
            if (e != null) e.remove();
        }
        stalkerId = null;
        stalkerTargetId = null;
        stalkerTicks = 0;
    }

    private void updateStalker(ServerWorld w) {
        if (stalkerId == null) return;
        Entity e = w.getEntity(stalkerId);
        ServerPlayerEntity p = stalkerTargetId == null ? null : w.getServer().getPlayerManager().getPlayer(stalkerTargetId);
        if (e == null || p == null || !p.isAlive() || p.isSpectator() || p.isCreative()) {
            clearStalker(w);
            return;
        }

        Vec3d toStalker = new Vec3d(e.getX() - p.getX(), 0, e.getZ() - p.getZ());
        Vec3d look = p.getRotationVec(1.0f);
        Vec3d flatLook = new Vec3d(look.x, 0, look.z);
        if (toStalker.lengthSquared() > 0.0001 && flatLook.lengthSquared() > 0.0001) {
            double dot = toStalker.normalize().dotProduct(flatLook.normalize());
            if (dot > 0.55) {
                BlockPos center = p.getBlockPos();
                for (BlockPos pos : BlockPos.iterateOutwards(center, 14, 6, 14)) {
                    BlockState s = w.getBlockState(pos);
                    if (s.isOf(Blocks.TORCH) || s.isOf(Blocks.WALL_TORCH)) {
                        w.setBlockState(pos, Blocks.AIR.getDefaultState(), 2);
                    }
                }
                w.playSound(null, center, SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.BLOCKS, 1.8f, 0.7f);
                w.playSound(null, center, SoundEvents.BLOCK_NOTE_BLOCK_BASEDRUM, SoundCategory.BLOCKS, 4.0f, 0.5f);
                w.playSound(null, center, SoundEvents.ENTITY_ENDERMAN_SCREAM, SoundCategory.HOSTILE, 1.4f, 0.5f);
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 25, 0, false, false));
                clearStalker(w);
                return;
            }
        }

        stalkerTicks--;
        if (stalkerTicks <= 0) clearStalker(w);
    }

    private void runEchoWave(ServerWorld w) {
        for (ServerPlayerEntity p : w.getPlayers()) {
            if (p.isSpectator() || p.isCreative()) continue;
            BlockPos base = p.getBlockPos().down();
            if (echoWave == 0) {
                if (w.getBlockState(base).isSolidBlock(w, base)) {
                    w.setBlockState(base, StoneFleshBlock.withStage(0), 2);
                }
                w.playSound(null, base.down(), SoundEvents.BLOCK_NOTE_BLOCK_BASEDRUM, SoundCategory.BLOCKS, 2.5f, 0.5f);
            } else if (echoWave == 1) {
                for (BlockPos near : BlockPos.iterateOutwards(p.getBlockPos(), 10, 4, 10)) {
                    BlockState s = w.getBlockState(near);
                    if (s.isOf(Blocks.TORCH) || s.isOf(Blocks.WALL_TORCH)) {
                        w.setBlockState(near, Blocks.AIR.getDefaultState(), 2);
                        w.playSound(null, near, SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.BLOCKS, 0.9f, 0.75f);
                    }
                }
                w.playSound(null, base.down(), SoundEvents.BLOCK_NOTE_BLOCK_BASEDRUM, SoundCategory.BLOCKS, 3.5f, 0.5f);
            } else {
                w.playSound(null, base.down(), SoundEvents.BLOCK_NOTE_BLOCK_BASEDRUM, SoundCategory.BLOCKS, 4.0f, 0.5f);
                p.sendMessage(new LiteralText("<" + p.getName().getString() + "> я не закрывал дверь"), false);
                p.damage(DamageSource.OUT_OF_WORLD, Float.MAX_VALUE);
            }
        }

        echoWave++;
        if (echoWave <= 2) {
            echoTimer = 400;
        } else {
            echoPending = false;
            guest = false;
        }
        markDirty();
    }

    void tick(ServerWorld w) {
        updateStalker(w);
        if (w.getTime() % 10 != 0) return;

        if (active && builtZ <= END + 3) {
            String fallbackName = "Игрок";
            for (ServerPlayerEntity p : w.getPlayers()) {
                if (inside(p)) {
                    fallbackName = p.getName().getString();
                    break;
                }
            }
            for (int i = 0; i < 12 && builtZ <= END + 3; i++, builtZ++) {
                buildSlice(w, builtZ, fallbackName);
            }
            markDirty();
        }

        if (echoPending) {
            echoTimer -= 10;
            if (echoTimer <= 0) {
                runEchoWave(w);
            }
        }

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

        String[] quietGlitches = {
            "§8[Сервер] §7Не удалось сохранить участок чанка (смещение Y)",
            "§8[Сервер] §7Повторный запрос геометрии тоннеля...",
            "§7§oБиом не определён",
            "§8[Сервер] §7Потерян пакет освещения (сектор 04)",
            "§7§oВысота не совпадает с картой мира"
        };
        String[] deepGlitches = {
            "§7§oТы уверен, что вышел из того же мира?",
            "§c§k0101§r §cНЕ ОБОРАЧИВАЙСЯ §k1010",
            "§4§k||||§r §4ПУЛЬС СОВПАДАЕТ §k||||",
            "§7§oСтены запомнили твои шаги",
            "§7§oВыход был на сто блоков выше"
        };

        for (ServerPlayerEntity p : w.getPlayers()) {
            if (!inside(p)) continue;
            int z = p.getBlockPos().getZ() - oz;
            if (closed >= 0 && z <= closed + 3) {
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.WITHER, 60, 0));
            }
            if (z > 90 && w.random.nextInt(28) == 0) {
                w.playSound(null, p.getBlockPos(), SoundEvents.ENTITY_RAVAGER_AMBIENT, SoundCategory.AMBIENT, 0.35f, 0.5f);
            }
            if (z > 130 && w.random.nextInt(18) == 0) {
                BlockPos behind = p.getBlockPos().offset(p.getHorizontalFacing().getOpposite(), 4);
                w.playSound(null, behind, SoundEvents.BLOCK_STONE_STEP, SoundCategory.PLAYERS, 0.55f, 0.85f);
            }
            if (z > 70 && w.random.nextInt(14) == 0) {
                BlockPos backTorch = p.getBlockPos().offset(p.getHorizontalFacing().getOpposite(), 5);
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos check = backTorch.up(dy);
                    if (w.getBlockState(check).isOf(Blocks.TORCH)) {
                        w.setBlockState(check, Blocks.AIR.getDefaultState(), 2);
                        w.playSound(null, check, SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.BLOCKS, 0.5f, 0.8f);
                        break;
                    }
                }
            }
            if (z > 85 && w.random.nextInt(9) == 0) {
                BlockPos target = p.getBlockPos().add(
                        w.random.nextInt(9) - 4,
                        w.random.nextInt(5) - 1,
                        w.random.nextInt(9) - 4
                );
                BlockState s = w.getBlockState(target);
                if (s.isOf(Blocks.STONE)) {
                    w.setBlockState(target, StoneFleshBlock.withStage(0), 2);
                } else if (s.isOf(BreathMod.STONE_FLESH)) {
                    int st = s.get(StoneFleshBlock.STAGE);
                    BlockState next = st < 2 ? StoneFleshBlock.withStage(st + 1) : BreathMod.FLESH.getDefaultState();
                    w.setBlockState(target, next, 2);
                }
            }
            if (z > 100 && w.random.nextInt(72) == 0) {
                String msg;
                if (z < 240) {
                    msg = quietGlitches[w.random.nextInt(quietGlitches.length)];
                } else if (!screamerUsed && stalkerId == null && w.random.nextInt(3) == 0) {
                    msg = "§c§k0101§r §cНЕ ОБОРАЧИВАЙСЯ §k1010";
                    spawnStalkerBehind(w, p);
                } else if (w.random.nextInt(4) == 0) {
                    msg = "<" + p.getName().getString() + "> я всё ещё в начале тоннеля";
                } else {
                    msg = deepGlitches[w.random.nextInt(deepGlitches.length)];
                }
                if (!msg.equals(lastGlitch)) {
                    lastGlitch = msg;
                    p.sendMessage(new LiteralText(msg), false);
                }
            }
        }

        if (front > 260 && w.getTime() % 40 < 20) {
            w.playSound(null, at(0, floor(END) + 1, HEART_Z), SoundEvents.BLOCK_NOTE_BLOCK_BASEDRUM,
                    SoundCategory.BLOCKS, 4f, 0.5f);
            if (w.getTime() % 40 == 0) {
                for (ServerPlayerEntity p : w.getPlayers()) {
                    if (!inside(p)) continue;
                    int z = p.getBlockPos().getZ() - oz;
                    boolean wallNear = closed >= 0 && z <= closed + 15;
                    if (z > 290 && (wallNear || w.random.nextInt(3) == 0)) {
                        p.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, wallNear ? 65 : 45, 0, false, false));
                    }
                }
            }
        }

        for (int z = Math.max(16, closed - 3); z <= closed && z < back; z++) fill(w, z, 9);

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

    void finish(ServerWorld w, ServerPlayerEntity player, boolean destroyed) {
        if (!active) return;
        clearStalker(w);
        active = false;
        guest = !destroyed;
        echoPending = destroyed;
        echoTimer = destroyed ? 1800 : 0;
        echoWave = 0;
        markDirty();
        if (destroyed) petrify(w);

        double tx = hasReturn ? retX + 0.5 : player.getX();
        double ty = hasReturn ? retY : player.getY();
        double tz = hasReturn ? retZ + 0.5 : player.getZ();
        BlockPos spawn = hasReturn ? new BlockPos(retX, retY, retZ) : player.getBlockPos();

        for (ServerPlayerEntity p : w.getPlayers()) {
            if (p != player && !inside(p)) continue;
            if (destroyed) p.removeScoreboardTag(ParasiteEntity.TAG);
            p.setSpawnPoint(World.OVERWORLD, spawn, 0f, true, false);
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 100, 0, false, false));
            p.teleport(w, tx, ty, tz, 0f, 0f);
            p.sendMessage(new LiteralText(destroyed ? "Шахта мертва. Кажется." : "Ты дома. Оно тоже."), false);
        }
    }

    private void petrify(ServerWorld w) {
        for (int z = -3; z <= Math.min(END + 3, builtZ); z++) {
            int c = Math.max(0, Math.min(END, z));
            for (int x = -15; x <= 15; x++) {
                for (int y = floor(c) - 4; y <= top(c) + 6; y++) {
                    BlockState s = w.getBlockState(at(x, y, z));
                    if (s.isOf(BreathMod.FLESH) || s.isOf(BreathMod.STONE_FLESH)) {
                        w.setBlockState(at(x, y, z), Blocks.STONE.getDefaultState(), 2);
                    }
                }
            }
        }
    }

    private void haunt(ServerWorld w) {
        for (ServerPlayerEntity p : w.getPlayers()) {
            if (p.isSpectator() || p.isCreative()) continue;
            if (w.random.nextInt(360) != 0) continue;
            BlockPos behind = p.getBlockPos().offset(p.getHorizontalFacing().getOpposite(), 4);
            w.playSound(null, behind, SoundEvents.ENTITY_RAVAGER_AMBIENT, SoundCategory.AMBIENT, 0.6f, 0.5f);
            if (w.random.nextInt(3) == 0) p.sendMessage(new LiteralText("Стена вздохнула"), true);
        }
    }

    void stop() {
        active = false;
        guest = false;
        echoPending = false;
        echoWave = 0;
        stalkerId = null;
        stalkerTargetId = null;
        stalkerTicks = 0;
        markDirty();
    }
}

