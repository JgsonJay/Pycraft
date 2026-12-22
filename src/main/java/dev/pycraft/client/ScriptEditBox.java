package dev.pycraft.client;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.widget.EditBoxWidget;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** A multi-line text box where Tab types four spaces, since Python needs indentation. */
final class ScriptEditBox extends EditBoxWidget {
    private static final int INDENT_WIDTH = 4;

    ScriptEditBox(TextRenderer textRenderer, int x, int y, int width, int height, Text placeholder) {
        super(textRenderer, x, y, width, height, placeholder, Text.translatable("pycraft.editor.script"));
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_TAB && isFocused()) {
            for (int i = 0; i < INDENT_WIDTH; i++) {
                charTyped(' ', 0);
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
