package dev.pycraft;

import com.mojang.serialization.Codec;
import dev.pycraft.block.CodeBlock;
import dev.pycraft.block.CodeBlockEntity;
import dev.pycraft.block.CodeBlockItem;
import dev.pycraft.network.ServerNetworking;
import dev.pycraft.python.PythonLocator;
import dev.pycraft.python.PythonRunner;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.MapColor;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.component.ComponentType;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

public class PyCraft implements ModInitializer {
    public static final String MOD_ID = "pycraft";

    /**
     * Runs scripts in the computer's own Python. Which Python is kept in config/pycraft.properties, and scripts run
     * in the game folder's pycraft folder, so that files a script saves (such as a plot) end up there.
     */
    public static final PythonRunner PYTHON = new PythonRunner(
            new PythonLocator(FabricLoader.getInstance().getConfigDir().resolve("pycraft.properties")),
            FabricLoader.getInstance().getGameDir().resolve("pycraft"));

    /** The script carried by a Code Block item, so the code survives breaking and placing the block. */
    public static final ComponentType<String> SCRIPT_COMPONENT = Registry.register(
            Registries.DATA_COMPONENT_TYPE, id("script"),
            ComponentType.<String>builder().codec(Codec.STRING).packetCodec(PacketCodecs.STRING).build());

    /** The mod's own creative inventory tab, so its blocks and items are easy to find and kept apart. */
    public static final RegistryKey<ItemGroup> CREATIVE_TAB = RegistryKey.of(RegistryKeys.ITEM_GROUP, id("pycraft"));

    private static final List<CodeBlock> CODE_BLOCKS = new ArrayList<>();
    private static final List<Item> CODE_BLOCK_ITEMS = new ArrayList<>();

    /** What a new plain Code Block holds: the import line every script of the player's own starts with. */
    public static final String CODE_BLOCK_STARTER = "import minecraft as mc\n";

    public static final CodeBlock CODE_BLOCK = registerCodeBlock("code_block", CODE_BLOCK_STARTER, false);
    public static final CodeBlock GOLD_TRAIL = registerCodeBlock("gold_trail", PrewrittenScripts.load("gold_trail"));
    public static final CodeBlock COUNTDOWN = registerCodeBlock("countdown", PrewrittenScripts.load("countdown"));
    public static final CodeBlock PATTERN = registerCodeBlock("pattern", PrewrittenScripts.load("pattern"));
    public static final CodeBlock PATTERN_FLIP = registerCodeBlock("pattern_flip", PrewrittenScripts.load("pattern_flip"));
    public static final CodeBlock PATTERN_ROTATE = registerCodeBlock("pattern_rotate", PrewrittenScripts.load("pattern_rotate"));
    public static final CodeBlock PATTERN_SHEAR = registerCodeBlock("pattern_shear", PrewrittenScripts.load("pattern_shear"));
    public static final CodeBlock PATTERN_SCALE = registerCodeBlock("pattern_scale", PrewrittenScripts.load("pattern_scale"));
    public static final CodeBlock PATTERN_INVERSE = registerCodeBlock("pattern_inverse", PrewrittenScripts.load("pattern_inverse"));
    public static final CodeBlock PLOT_MAP = registerCodeBlock("plot_map", PrewrittenScripts.load("plot_map"));
    public static final CodeBlock MATRIX_QUIZ = registerCodeBlock("matrix_quiz", PrewrittenScripts.load("matrix_quiz"));
    public static final CodeBlock IMAGE_MAP = registerCodeBlock("image_map", PrewrittenScripts.load("image_map"));

    public static final BlockEntityType<CodeBlockEntity> CODE_BLOCK_ENTITY = Registry.register(
            Registries.BLOCK_ENTITY_TYPE, id("code_block"),
            BlockEntityType.Builder.create(CodeBlockEntity::new, CODE_BLOCKS.toArray(new CodeBlock[0])).build());

    /**
     * Registers a prewritten Code Block and its item: the item already contains {@code defaultScript} when it comes
     * from the creative inventory or {@code /give}.
     */
    private static CodeBlock registerCodeBlock(String name, String defaultScript) {
        return registerCodeBlock(name, defaultScript, true);
    }

    /**
     * Registers a Code Block and its item. A new block holds {@code defaultScript}; a prewritten block's item also
     * carries it, and its tooltip says that its script explains itself. A broken block drops nothing: the editor's
     * Save button gives a named copy instead.
     */
    private static CodeBlock registerCodeBlock(String name, String defaultScript, boolean prewritten) {
        CodeBlock block = Registry.register(Registries.BLOCK, id(name), new CodeBlock(
                AbstractBlock.Settings.create().mapColor(MapColor.GRAY).strength(1.5f, 6.0f).dropsNothing(), defaultScript));
        Item.Settings itemSettings = new Item.Settings();
        if (prewritten) {
            itemSettings.component(SCRIPT_COMPONENT, defaultScript);
        }
        CODE_BLOCKS.add(block);
        CODE_BLOCK_ITEMS.add(Registry.register(Registries.ITEM, id(name),
                new CodeBlockItem(block, itemSettings, name, prewritten)));
        return block;
    }

    public static Identifier id(String path) {
        return Identifier.of(MOD_ID, path);
    }

    /** The chat message every player sees on joining a world, saying where to find the blocks. */
    public static final String WELCOME_KEY = "pycraft.welcome";

    @Override
    public void onInitialize() {
        Registry.register(Registries.ITEM_GROUP, CREATIVE_TAB, FabricItemGroup.builder()
                .icon(() -> new ItemStack(CODE_BLOCK))
                .displayName(Text.translatable("itemGroup.pycraft"))
                .entries((context, entries) -> CODE_BLOCK_ITEMS.forEach(entries::add))
                .build());
        ServerNetworking.register();
        ServerLifecycleEvents.SERVER_STARTING.register(server -> PYTHON.warmUp());
        // A new player would not otherwise know where the mod's blocks are.
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            handler.getPlayer().sendMessage(Text.translatable(WELCOME_KEY));
            GuideScoreboard.show(server);
        });
        // The guide moves on by itself once its objective is done.
        ServerTickEvents.END_SERVER_TICK.register(GuideScoreboard::tick);
        // Leaving the world must not leave a script running in the background.
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> PYTHON.stop());
    }
}
