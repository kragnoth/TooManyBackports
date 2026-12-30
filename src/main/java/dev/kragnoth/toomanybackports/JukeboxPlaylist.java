package dev.kragnoth.toomanybackports;

import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoubleBlockCombiner;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** A single chest on top of a jukebox is its playlist: the jukebox keeps swapping its disc for the chest's next one. */
public final class JukeboxPlaylist {
    /** Added to jukeboxes by JukeboxBlockEntityMixin: the chest slot the current disc came from, or -1. */
    public interface Position {
        int toomanybackports$playlistPosition();

        void toomanybackports$setPlaylistPosition(int slot);
    }

    private static final TagKey<Block> CONTAINERS =
        TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(TooManyBackports.MOD_ID, "jukebox_containers"));
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, TooManyBackports.MOD_ID);
    public static final Supplier<MenuType<Menu>> MENU = MENUS.register("jukebox", () -> new MenuType<>(Menu::new, FeatureFlags.VANILLA_SET));

    private JukeboxPlaylist() {
    }

    static void register(IEventBus modBus) {
        MENUS.register(modBus);
    }

    public static boolean hasPlaylist(LevelReader level, BlockPos jukebox) {
        if (!Feature.JUKEBOX_PLAYLISTS.isEnabled()) {
            return false;
        }
        BlockPos above = jukebox.above();
        BlockState state = level.getBlockState(above);
        return state.is(CONTAINERS) && level.getBlockEntity(above) instanceof Container
            && (!(state.getBlock() instanceof ChestBlock) || ChestBlock.getBlockType(state) == DoubleBlockCombiner.BlockType.SINGLE);
    }

    /** Runs each tick on the server, with or without a disc in the jukebox. */
    public static void tick(Level level, BlockPos pos, BlockState state, JukeboxBlockEntity jukebox) {
        ItemStack current = jukebox.getTheItem();
        if (level.isClientSide() || jukebox.getSongPlayer().isPlaying() || !current.isEmpty() && !isDisc(current) || !hasPlaylist(level, pos)) {
            return;
        }
        Container chest = (Container) level.getBlockEntity(pos.above());
        Position position = (Position) jukebox;
        int next = next(chest, position.toomanybackports$playlistPosition());
        position.toomanybackports$setPlaylistPosition(next);
        if (next >= 0) {
            ItemStack disc = chest.getItem(next);
            chest.setItem(next, current);
            jukebox.setTheItem(disc);
        } else if (!current.isEmpty()) {
            jukebox.setTheItem(current);
        }
    }

    /** The first slot with a disc after this one, starting over at the end, or -1 if there is none. */
    private static int next(Container chest, int slot) {
        int size = chest.getContainerSize();
        int start = Math.clamp(slot, -1, size);
        for (int offset = 1; offset <= size; offset++) {
            int candidate = (start + offset) % size;
            if (isDisc(chest.getItem(candidate))) {
                return candidate;
            }
        }
        return -1;
    }

    private static boolean isDisc(ItemStack stack) {
        return stack.has(DataComponents.JUKEBOX_PLAYABLE);
    }

    /** A chest that also tells the client which disc plays next. */
    public static final class Menu extends ChestMenu {
        private final ContainerData position;

        private Menu(int id, Inventory inventory) {
            this(id, inventory, new SimpleContainer(27), new SimpleContainerData(1));
        }

        public Menu(int id, Inventory inventory, Container chest, JukeboxBlockEntity jukebox) {
            this(id, inventory, chest, new ContainerData() {
                @Override
                public int get(int index) {
                    return ((Position) jukebox).toomanybackports$playlistPosition();
                }

                @Override
                public void set(int index, int value) {
                }

                @Override
                public int getCount() {
                    return 1;
                }
            });
        }

        private Menu(int id, Inventory inventory, Container chest, ContainerData position) {
            super(MENU.get(), id, inventory, chest, 3);
            this.position = position;
            addDataSlots(position);
        }

        public int nextSlot() {
            return next(getContainer(), position.get(0));
        }
    }
}
