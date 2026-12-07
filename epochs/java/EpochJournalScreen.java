package net.kyaulabs.afterhours.client;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.kyaulabs.afterhours.client.JournalBook.Chapter;
import net.kyaulabs.afterhours.client.JournalBook.Quest;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.advancements.AdvancementWidgetType;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

public final class EpochJournalScreen extends Screen {
    private static final JournalBook BOOK = JournalBook.BOOK;
    private static final int WIDTH = 252, HEIGHT = 140, GOLD = 0xffffd173, PAPER = 0xffeee5d2;
    // The window texture's flat title strip spans rows 3 through 16.
    private static final int HEADER_TOP = 3, HEADER_HEIGHT = 14, GUIDE_HEIGHT = 12;
    private static final int TAB_WIDTH = 26, TAB_RISE = 28, ARROW_SIZE = 16;
    private static final List<Chapter> TABS = BOOK.chapters();
    private static final boolean PAGED = TABS.size() > WIDTH / TAB_WIDTH;
    private static final int TABS_PER_PAGE = (PAGED ? WIDTH - 2 * (ARROW_SIZE + 4) : WIDTH) / TAB_WIDTH;
    private static final Identifier WINDOW = Identifier.withDefaultNamespace("textures/gui/advancements/window.png");
    private static final Identifier STONE = Identifier.withDefaultNamespace("textures/gui/advancements/backgrounds/stone.png");
    private static final Identifier CHECK = Identifier.withDefaultNamespace("icon/checkmark");
    private static final Identifier LOCK = Identifier.withDefaultNamespace("container/cartography_table/locked");
    private final Screen parent;
    private final String requested;
    private Set<String> completed = Set.of();
    private Chapter chapter;
    private Quest selected;
    private List<FormattedCharSequence> story;
    private int left, top;
    private int tabPage = -1;

    public EpochJournalScreen(Screen parent, String requested) {
        super(Component.literal("Epoch journal"));
        this.parent = parent;
        this.requested = requested;
    }

    private Set<String> readProgress() {
        var result = new HashSet<String>();
        var connection = minecraft.getConnection();
        if (connection != null) connection.getAdvancements().progress().forEach((holder, progress) -> {
            if (holder.id().getNamespace().equals("afterhours_epochs") && progress.isDone())
                result.add(holder.id().getPath());
        });
        return result;
    }

    @Override
    public void tick() {
        if (!readProgress().equals(completed)) rebuildWidgets();
    }

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        completed = readProgress();
        if (chapter == null) {
            var ages = BOOK.chapters().stream().filter(c -> c.track().equals("main")).toList();
            chapter = BOOK.chapters().stream().filter(c -> c.id().equals(requested)).findFirst()
                    .orElseGet(() -> ages.stream().filter(c -> !completed.contains(c.quests().getLast().id()))
                            .findFirst().orElse(ages.getLast()));
        }
        if (selected == null) selected = chapter.quests().stream().filter(q -> !q.optional() && !completed.contains(q.id()))
                .findFirst().orElse(chapter.quests().getLast());
        story = font.split(Component.literal(selected.story()), 224);
        if (selected.structure() != null) {
            addRenderableWidget(Button.builder(Component.literal("View in 3D"), button ->
                    minecraft.gui.setScreen(JournalStructures.open(selected.structure(), this)))
                    .bounds(left + 137, headerY(GUIDE_HEIGHT), 62, GUIDE_HEIGHT).build());
        }
        if (tabPage < 0) tabPage = TABS.indexOf(chapter) / TABS_PER_PAGE;
        addChapterTabs();
        for (int i = 0; i < chapter.quests().size(); i++) {
            Quest q = chapter.quests().get(i);
            var icon = JournalBook.item(q.icon());
            var frame = completed.contains(q.id()) ? AdvancementWidgetType.OBTAINED : AdvancementWidgetType.UNOBTAINED;
            var shape = i == chapter.quests().size() - 1 ? AdvancementType.GOAL : AdvancementType.TASK;
            String state = state(q);
            iconButton(nodeX(i), top + 28, 26, 26, q.title(), q.title() + " · " + state + "\n" + q.description(),
                    () -> select(chapter, q), (g, x, y) -> {
                        if (q == selected) g.outline(x - 2, y - 2, 30, 30, GOLD);
                        g.blitSprite(RenderPipelines.GUI_TEXTURED, frame.frameSprite(shape), x, y, 26, 26);
                        g.item(icon, x + 5, y + 5);
                        if (completed.contains(q.id()) || state.equals("Locked"))
                            g.blitSprite(RenderPipelines.GUI_TEXTURED, completed.contains(q.id()) ? CHECK : LOCK,
                                    x + 17, y + 17, 9, 9);
                    });
        }
        int priorIndex=0;
        for (String prior : prerequisites(selected)) {
            int px = left+12+22*priorIndex++;
            for (Chapter c : BOOK.chapters()) for (Quest q : c.quests()) if (q.id().equals(prior)) {
                var icon = JournalBook.item(q.icon());
                iconButton(px, top + 111, 20, 20, q.title(), "Requires " + q.title() + " · " + state(c, q),
                        () -> select(c, q), (g, x, y) -> slot(g, x, y, icon, 1));
            }
        }
    }

    private long count(Chapter c) {
        return c.quests().stream().filter(q -> completed.contains(q.id())).count();
    }

    private void addChapterTabs() {
        int first = tabPage * TABS_PER_PAGE;
        int length = Math.min(TABS_PER_PAGE, TABS.size() - first);
        int rowLeft = left + (WIDTH - Math.min(TABS_PER_PAGE, TABS.size()) * TAB_WIDTH) / 2;
        for (int slot = 0; slot < length; slot++) {
            Chapter c = TABS.get(first + slot);
            boolean selectedTab = c == chapter;
            // Vanilla supplies seven tab textures, with distinct outside edges.
            int variant = slot == length - 1 && slot > 0 ? 7 : Math.min(slot + 1, 6);
            var sprite = Identifier.withDefaultNamespace("container/creative_inventory/tab_top_"
                    + (selectedTab ? "selected_" : "unselected_") + variant);
            boolean locked = c.requires() != null && !completed.contains(c.requires());
            var icon = Identifier.parse("afterhours_epochs:chapters/" + (locked ? "locked/" : "") + c.id());
            String label = c.title() + (c.track().equals("side") ? " (optional)" : "");
            String progress = locked ? "Locked" : count(c) + "/" + c.quests().size();
            iconButton(rowLeft + slot * TAB_WIDTH, top - TAB_RISE, TAB_WIDTH, TAB_RISE,
                    label, label + " · " + progress, () -> select(c, null),
                    (g, x, y) -> {
                        if (!selectedTab) g.enableScissor(x, y, x + TAB_WIDTH, top);
                        g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, TAB_WIDTH, 32);
                        if (!selectedTab) g.disableScissor();
                        g.blitSprite(RenderPipelines.GUI_TEXTURED, icon, x + 5, y + 9, 16, 16);
                    });
        }
        if (PAGED) {
            pageArrow(left + 2, -1, tabPage > 0);
            pageArrow(left + WIDTH - 2 - ARROW_SIZE, 1, first + length < TABS.size());
        }
    }

    private void pageArrow(int x, int direction, boolean enabled) {
        var label = Component.literal(direction < 0 ? "Previous chapters" : "Next chapters");
        var button = Button.builder(Component.literal(direction < 0 ? "<" : ">"), ignored -> {
            tabPage += direction;
            rebuildWidgets();
        }).bounds(x, top - (TAB_RISE + ARROW_SIZE) / 2, ARROW_SIZE, ARROW_SIZE)
                .tooltip(Tooltip.create(label)).createNarration(defaultText -> label.copy()).build();
        button.active = enabled;
        addRenderableWidget(button);
    }

    private int nodeX(int index) {
        int n = chapter.quests().size();
        int spacing = Math.min(52, (WIDTH - 36) / Math.max(1, n - 1));
        return left + (WIDTH - (n - 1) * spacing - 26) / 2 + index * spacing;
    }

    private int headerY(int elementHeight) {
        return top + HEADER_TOP + (HEADER_HEIGHT - elementHeight) / 2;
    }

    private java.util.List<String> prerequisites(Chapter c, Quest q) {
        int i = c.quests().indexOf(q);
        if (q.after() != null) return q.after().isEmpty() && c.requires() != null ? java.util.List.of(c.requires()) : q.after();
        String prior=i==0?c.requires():c.quests().get(i-1).id();
        return prior==null?java.util.List.of():java.util.List.of(prior);
    }

    private java.util.List<String> prerequisites(Quest q) { return prerequisites(chapter, q); }
    private String state(Quest q) { return state(chapter, q); }
    private String state(Chapter c, Quest q) {
        if (completed.contains(q.id())) return "Complete";
        return completed.containsAll(prerequisites(c,q)) ? "Available" : "Locked";
    }

    private void select(Chapter c, Quest q) {
        chapter = c;
        tabPage = TABS.indexOf(c) / TABS_PER_PAGE;
        selected = q;
        rebuildWidgets();
    }

    @FunctionalInterface
    private interface IconDraw { void draw(GuiGraphicsExtractor g, int x, int y); }

    private void iconButton(int x, int y, int w, int h, String label, String tip, Runnable action, IconDraw icon) {
        var button = new Button(x, y, w, h, Component.literal(label), ignored -> action.run(), message -> message.get()) {
            @Override protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float delta) {
                icon.draw(g, getX(), getY());
                if (isFocused()) g.outline(getX(), getY(), getWidth(), getHeight(), -1);
            }
        };
        button.setTooltip(Tooltip.create(Component.literal(tip)));
        addRenderableWidget(button);
    }

    private void drawQuestLinks(GuiGraphicsExtractor g) {
        var quests = chapter.quests();
        if (quests.size() < 2) return;
        if (quests.stream().noneMatch(q -> q.after() != null)) {
            int first = nodeX(0) + 13, last = nodeX(quests.size() - 1) + 13;
            g.fill(first, top + 39, last, top + 43, 0xff211e1b);
            g.fill(first, top + 40, last, top + 42, 0xffcebb95);
            return;
        }
        // In a branching chapter, trace the requirements of the selected node.
        int end = nodeX(quests.indexOf(selected)) + 13;
        for (int i = 0; i < quests.size(); i++) {
            var parent = quests.get(i);
            if (!prerequisites(selected).contains(parent.id())) continue;
            int start = nodeX(i) + 13;
            int color = completed.contains(parent.id()) ? GOLD : 0xffcebb95;
            g.fill(start - 1, top + 53, start + 1, top + 59, color);
            g.fill(Math.min(start, end), top + 57, Math.max(start, end), top + 59, color);
            g.fill(end - 1, top + 53, end + 1, top + 59, color);
        }
    }

    private void slot(GuiGraphicsExtractor g, int x, int y, ItemStack icon, int count) {
        g.fill(x, y, x + 20, y + 20, 0xff27221e);
        g.outline(x, y, 20, 20, 0xff6b6052);
        g.item(icon, x + 2, y + 2);
        if (count > 1) g.itemDecorations(font, icon, x + 2, y + 2, Integer.toString(count));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        g.enableScissor(left + 8, top + 17, left + 244, top + 133);
        for (int x = 8; x < 244; x += 16) for (int y = 17; y < 133; y += 16)
            g.blit(RenderPipelines.GUI_TEXTURED, STONE, left + x, top + y, 0, 0, 16, 16, 16, 16);
        g.fill(left + 8, top + 17, left + 244, top + 133, 0x66000000);
        g.disableScissor();
        drawQuestLinks(g);
        g.fill(left + 8, top + 61, left + 244, top + 133, 0xff22201d);
        g.fill(left + 8, top + 61, left + 244, top + 62, 0xff796c55);
        g.blit(RenderPipelines.GUI_TEXTURED, WINDOW, left, top, 0, 0, WIDTH, HEIGHT, 256, 256);
        int titleY = headerY(font.lineHeight) + 1;
        g.text(font, chapter.title(), left + 10, titleY, 0xff37332d, false);
        String progress = count(chapter) + " / " + chapter.quests().size();
        g.text(font, progress, left + 241 - font.width(progress), titleY, 0xff37332d, false);
        g.text(font, selected.title(), left + 13, top + 67, GOLD);
        String state = state(selected);
        g.text(font, state, left + 239 - font.width(state), top + 67, 0xffc9c3b7);
        int storyY = top + 79;
        for (var line : story) {
            g.text(font, line, left + 13, storyY, PAPER, false);
            storyY += font.lineHeight;
        }
        int inputX = left+12+(prerequisites(selected).isEmpty()?0:20+22*prerequisites(selected).size());
        if (!prerequisites(selected).isEmpty()) g.text(font, "After", left + 12, top + 100, PAPER, false);
        var recipe = selected.summon() == null ? Component.literal("Uses") : JournalBook.item(selected.summon()).getHoverName();
        g.text(font, recipe, inputX, top + 100, PAPER, false);
        g.text(font, "Reward", left + 194, top + 100, PAPER, false);
        for (var entry : selected.materials().entrySet()) {
            var item = JournalBook.item(entry.getKey());
            slot(g, inputX, top + 111, item, entry.getValue());
            if (over(mx, my, inputX, top + 111, 20, 20)) {
                var tip = Component.literal(entry.getValue() + " × ").append(item.getHoverName());
                String source = chapter.source(entry.getKey());
                if (source == null) g.setTooltipForNextFrame(tip, mx, my);
                else {
                    tip.append("\n").append(Component.literal(source).withStyle(net.minecraft.ChatFormatting.GRAY));
                    g.setTooltipForNextFrame(font.split(tip, Math.min(195, width - 24)), mx, my);
                }
            }
            inputX += 22;
        }
        var reward = selected.reward();
        int rewardX = left + 194;
        if (reward.item() != null) {
            var item = JournalBook.item(reward.item());
            slot(g, rewardX, top + 111, item, reward.count());
            if (over(mx, my, rewardX, top + 111, 20, 20))
                g.setTooltipForNextFrame(Component.literal(reward.count() + " × ").append(item.getHoverName()), mx, my);
            rewardX += 22;
        }
        if (reward.experience() > 0) {
            slot(g, rewardX, top + 111, JournalBook.item("minecraft:experience_bottle"),
                    reward.item() == null ? 1 : reward.experience());
            if (reward.item() == null) g.text(font, reward.experience() + " XP", rewardX + 22, top + 117, GOLD, false);
            if (over(mx, my, rewardX, top + 111, reward.item() == null ? 48 : 20, 20))
                g.setTooltipForNextFrame(Component.literal(reward.experience() + " experience points"), mx, my);
        }
        super.extractRenderState(g, mx, my, delta);
    }

    private static boolean over(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override public Component getNarrationMessage() {
        if (selected == null) return getTitle();
        var message = getTitle().copy().append(". " + chapter.title() + ". " + selected.title() + ". "
                + state(selected) + ". " + selected.story() + " " + selected.description());
        for (String prior : prerequisites(selected))
        for (Chapter c : BOOK.chapters()) for (Quest q : c.quests()) if (q.id().equals(prior))
            message.append(" Requires " + q.title() + ".");
        if (selected.summon() != null)
            message.append(" Hex Workbench recipe for ").append(JournalBook.item(selected.summon()).getHoverName()).append(".");
        selected.materials().forEach((id, n) -> {
            message.append(" " + n + " × ").append(JournalBook.item(id).getHoverName());
            if (chapter.source(id) != null) message.append(". " + chapter.source(id));
        });
        var reward = selected.reward();
        message.append(". Earns ");
        if (reward.item() != null) message.append(reward.count() + " × ").append(JournalBook.item(reward.item()).getHoverName());
        if (reward.experience() > 0) message.append(" " + reward.experience() + " experience points");
        return message;
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { minecraft.gui.setScreen(parent); }
    @Override public boolean keyPressed(KeyEvent event) {
        if (EpochJournalClient.journalKey.matches(event)) { onClose(); return true; }
        return super.keyPressed(event);
    }
}
