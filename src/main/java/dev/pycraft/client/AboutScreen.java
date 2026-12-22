package dev.pycraft.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

/**
 * The "About the mod" page opened from the title screen: the README-like text of {@link AboutPage}, scrollable, with
 * each block's and advancement's icon at the start of its line. A web address is underlined and can be clicked; Minecraft
 * asks before opening it in the browser.
 */
public class AboutScreen extends Screen {
    private static final int MAX_TEXT_WIDTH = 360;
    private static final int TOP = 32;
    private static final int BOTTOM_MARGIN = 36;
    private static final int LINE_HEIGHT = 11;
    private static final int SCROLL_STEP = 3 * LINE_HEIGHT;
    /** An item icon is 16 pixels; a line that starts with one is taller, so icons on neighbouring lines do not touch. */
    private static final int ICON_SIZE = 16;
    private static final int ICON_LINE_HEIGHT = ICON_SIZE + 2;
    /** How far the text of an icon line, and the rest of it on the lines below, starts after the icon. */
    private static final int ICON_INDENT = ICON_SIZE + 4;

    /**
     * One line on screen; a gap line (null text) separates paragraphs. {@code icon} is drawn at its start, or is
     * empty; {@code indent} is how far its text starts from the left.
     */
    private record ShownLine(OrderedText text, ItemStack icon, int indent, int height) {
    }

    private final Screen parent;
    private final List<ShownLine> shownLines = new ArrayList<>();
    private int scroll;

    public AboutScreen(Screen parent) {
        super(Text.translatable("pycraft.about.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        shownLines.clear();
        int textWidth = textWidth();
        for (String line : AboutPage.load()) {
            boolean heading = AboutPage.isHeading(line);
            // a blank line in the file, and every heading after the first, leave one empty line (never two in a row)
            if (line.isBlank() || heading) {
                boolean afterGap = shownLines.isEmpty() || shownLines.get(shownLines.size() - 1).text() == null;
                if (!afterGap) {
                    shownLines.add(new ShownLine(null, ItemStack.EMPTY, 0, LINE_HEIGHT));
                }
                if (line.isBlank()) {
                    continue;
                }
            }
            Text text = withLink(AboutPage.withoutMarks(line));
            if (heading) {
                text = text.copy().formatted(Formatting.GREEN, Formatting.BOLD);
            }
            ItemStack icon = AboutPage.icon(line).map(id -> new ItemStack(Registries.ITEM.get(Identifier.of(id))))
                    .orElse(ItemStack.EMPTY);
            int indent = icon.isEmpty() ? 0 : ICON_INDENT;
            List<OrderedText> wrapped = textRenderer.wrapLines(text, textWidth - indent);
            for (int i = 0; i < wrapped.size(); i++) {
                boolean first = i == 0;
                shownLines.add(new ShownLine(wrapped.get(i), first ? icon : ItemStack.EMPTY, indent,
                        first && !icon.isEmpty() ? ICON_LINE_HEIGHT : LINE_HEIGHT));
            }
        }
        scroll = Math.min(scroll, maxScroll());
        addDrawableChild(ButtonWidget.builder(ScreenTexts.DONE, button -> close())
                .dimensions(width / 2 - 100, height - 28, 200, 20).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 12, 0xFFFFFF);
        int left = (width - textWidth()) / 2;
        int bottom = height - BOTTOM_MARGIN;
        context.enableScissor(0, TOP, width, bottom);
        int y = TOP - scroll;
        for (ShownLine line : shownLines) {
            if (line.text() != null && y + line.height() > TOP && y < bottom) {
                if (line.icon().isEmpty()) {
                    context.drawTextWithShadow(textRenderer, line.text(), left + line.indent(), y, 0xE0E0E0);
                } else {
                    context.drawItem(line.icon(), left, y);
                    // the text sits in the middle of the icon's height
                    int textY = y + (ICON_SIZE - textRenderer.fontHeight) / 2 + 1;
                    context.drawTextWithShadow(textRenderer, line.text(), left + line.indent(), textY, 0xE0E0E0);
                }
            }
            y += line.height();
        }
        context.disableScissor();
    }

    /** The text, with its web address (if any) underlined in blue and opening in the browser when clicked. */
    private static Text withLink(String shown) {
        return AboutPage.link(shown).map(url -> {
            int start = shown.indexOf(url);
            MutableText text = Text.literal(shown.substring(0, start));
            text.append(Text.literal(url).setStyle(Style.EMPTY.withColor(Formatting.BLUE).withUnderline(true)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, url))));
            return (Text) text.append(shown.substring(start + url.length()));
        }).orElse(Text.literal(shown));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (mouseY < TOP || mouseY >= height - BOTTOM_MARGIN) {
            return false;
        }
        int left = (width - textWidth()) / 2;
        int y = TOP - scroll;
        for (ShownLine line : shownLines) {
            if (line.text() != null && line.icon().isEmpty() && mouseY >= y && mouseY < y + line.height()) {
                Style style = textRenderer.getTextHandler().getStyleAt(line.text(), (int) mouseX - left - line.indent());
                return style != null && handleTextClick(style);
            }
            y += line.height();
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        scroll = Math.max(0, Math.min(maxScroll(), scroll - (int) (verticalAmount * SCROLL_STEP)));
        return true;
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }

    private int textWidth() {
        return Math.min(MAX_TEXT_WIDTH, width - 40);
    }

    private int maxScroll() {
        int pageHeight = shownLines.stream().mapToInt(ShownLine::height).sum();
        return Math.max(0, pageHeight - (height - BOTTOM_MARGIN - TOP));
    }
}
