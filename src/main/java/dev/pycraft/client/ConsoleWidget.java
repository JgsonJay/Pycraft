package dev.pycraft.client;

import java.util.List;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.widget.ScrollableWidget;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;

/** A read-only scrolling text area that shows a script's output and follows new lines. */
final class ConsoleWidget extends ScrollableWidget {
    private static final int TEXT_COLOR = 0xFFE0E0E0;
    private static final int PLACEHOLDER_COLOR = 0xFF808080;

    private final TextRenderer textRenderer;
    private final Text placeholder;
    private List<OrderedText> lines = List.of();
    private String text = "";

    ConsoleWidget(TextRenderer textRenderer, int x, int y, int width, int height, Text placeholder) {
        super(x, y, width, height, Text.translatable("pycraft.editor.console"));
        this.textRenderer = textRenderer;
        this.placeholder = placeholder;
    }

    void setText(String newText) {
        boolean followOutput = getScrollY() >= getMaxScrollY() - 1;
        text = newText;
        lines = textRenderer.wrapLines(Text.literal(text), width - getPaddingDoubled() - getScrollerWidth());
        if (followOutput) {
            setScrollY(getMaxScrollY());
        }
    }

    @Override
    protected int getContentsHeight() {
        return lines.size() * textRenderer.fontHeight;
    }

    @Override
    protected double getDeltaYPerScroll() {
        return textRenderer.fontHeight;
    }

    @Override
    protected void renderContents(DrawContext context, int mouseX, int mouseY, float delta) {
        int x = getX() + getPadding();
        int y = getY() + getPadding();
        if (text.isEmpty()) {
            context.drawText(textRenderer, placeholder, x, y, PLACEHOLDER_COLOR, false);
            return;
        }
        for (OrderedText line : lines) {
            context.drawText(textRenderer, line, x, y, TEXT_COLOR, false);
            y += textRenderer.fontHeight;
        }
    }

    @Override
    protected void appendClickableNarrations(NarrationMessageBuilder builder) {
        builder.put(net.minecraft.client.gui.screen.narration.NarrationPart.TITLE, getMessage());
    }
}
