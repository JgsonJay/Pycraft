package dev.pycraft.client;

import dev.pycraft.PyCraft;
import dev.pycraft.network.OpenEditorPayload;
import dev.pycraft.network.ScriptOutputPayload;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.itemgroup.v1.FabricCreativeInventoryScreen;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.block.Block;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;
import net.minecraft.registry.Registries;

public class PyCraftClient implements ClientModInitializer {
    private final FirstCreativeTab firstCreativeTab = new FirstCreativeTab();

    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(OpenEditorPayload.ID, (payload, context) -> {
            // a demo block with a demo page opens on its picture; anything else on the script editor
            Block block = context.client().world.getBlockState(payload.pos()).getBlock();
            String blockName = Registries.BLOCK.getId(block).getPath();
            context.client().setScreen(new CodeEditorScreen(payload.pos(), payload.script(),
                    DemoPage.forBlock(blockName).orElse(null), payload.customName(), block.getName().getString()));
        });
        ClientPlayNetworking.registerGlobalReceiver(ScriptOutputPayload.ID, (payload, context) -> {
            if (MinecraftClient.getInstance().currentScreen instanceof CodeEditorScreen editor
                    && editor.isEditing(payload.pos())) {
                editor.showOutput(payload.output(), payload.finished());
            }
        });
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof TitleScreen titleScreen) {
                addAboutButton(titleScreen, width);
            }
            // mod tabs sit on page 2, so the first look at the Creative inventory goes straight to PyCraft's
            if (screen instanceof CreativeInventoryScreen creative && firstCreativeTab.shouldSwitch()) {
                ((FabricCreativeInventoryScreen) creative)
                        .setSelectedItemGroup(Registries.ITEM_GROUP.get(PyCraft.CREATIVE_TAB));
            }
        });
    }

    /** Puts an "About the mod" button under the title screen's own buttons, in their 200-wide column. */
    private static void addAboutButton(TitleScreen screen, int width) {
        List<ClickableWidget> buttons = Screens.getButtons(screen);
        int columnLeft = width / 2 - 100;
        int lowestBottom = buttons.stream()
                .filter(button -> button.getX() >= columnLeft && button.getX() + button.getWidth() <= columnLeft + 200)
                .mapToInt(button -> button.getY() + button.getHeight())
                .max().orElse(screen.height / 4 + 48);
        buttons.add(ButtonWidget.builder(Text.translatable(AboutPage.BUTTON_KEY),
                        button -> MinecraftClient.getInstance().setScreen(new AboutScreen(screen)))
                .dimensions(columnLeft, lowestBottom + 4, 200, 20).build());
    }
}
