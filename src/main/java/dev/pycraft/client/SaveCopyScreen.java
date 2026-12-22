package dev.pycraft.client;

import dev.pycraft.block.SavedCopy;
import java.util.function.Consumer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/**
 * The prompt the editor's Save button opens: the player types a name for the copy and presses Enter (the button or
 * the key). Cancel or Escape goes back to the editor.
 */
public class SaveCopyScreen extends Screen {
    private static final int FIELD_WIDTH = 200;
    private static final int HEIGHT = 20;
    private static final int GAP = 4;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GREY = 0xFFA0A0A0;

    private final Screen editor;
    private final Consumer<String> onEnter;
    private String name;
    private TextFieldWidget nameField;
    private ButtonWidget enterButton;

    /**
     * @param startingName the name the box starts with, all selected, so typing replaces it and Enter keeps it
     * @param onEnter given the valid name when the player presses Enter
     */
    public SaveCopyScreen(Screen editor, String startingName, Consumer<String> onEnter) {
        super(Text.translatable("pycraft.save.title"));
        this.editor = editor;
        this.name = startingName;
        this.onEnter = onEnter;
    }

    @Override
    protected void init() {
        int left = (width - FIELD_WIDTH) / 2;
        int top = height / 2 - HEIGHT;
        nameField = new TextFieldWidget(textRenderer, left, top, FIELD_WIDTH, HEIGHT, Text.translatable("pycraft.save.name"));
        nameField.setMaxLength(SavedCopy.MAX_NAME_LENGTH);
        nameField.setText(name);
        nameField.setCursorToEnd(false);
        nameField.setSelectionEnd(0);
        nameField.setChangedListener(typed -> {
            name = typed;
            updateEnterButton();
        });
        addDrawableChild(nameField);
        setInitialFocus(nameField);
        int buttonWidth = (FIELD_WIDTH - GAP) / 2;
        int buttonsTop = top + HEIGHT + 3 * GAP;
        enterButton = addDrawableChild(ButtonWidget.builder(Text.translatable("pycraft.save.enter"), pressed -> enter())
                .dimensions(left, buttonsTop, buttonWidth, HEIGHT).build());
        addDrawableChild(ButtonWidget.builder(ScreenTexts.CANCEL, pressed -> close())
                .dimensions(left + buttonWidth + GAP, buttonsTop, buttonWidth, HEIGHT).build());
        updateEnterButton();
    }

    private void updateEnterButton() {
        enterButton.active = SavedCopy.validName(name).isPresent();
    }

    private void enter() {
        SavedCopy.validName(name).ifPresent(onEnter);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            enter();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        int top = nameField.getY();
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, top - 3 * GAP - 2 * textRenderer.fontHeight, WHITE);
        context.drawCenteredTextWithShadow(textRenderer, Text.translatable("pycraft.save.hint"), width / 2,
                top - 2 * GAP - textRenderer.fontHeight, GREY);
    }

    /** Back to the editor, with its script as it was. */
    @Override
    public void close() {
        client.setScreen(editor);
    }
}
