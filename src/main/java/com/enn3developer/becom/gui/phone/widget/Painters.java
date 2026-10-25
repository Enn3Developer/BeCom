package com.enn3developer.becom.gui.phone.widget;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** The painter of each kind of widget (docs/app-api.md §8.2 to §8.6). */
final class Painters {

    private static final Map<String, WidgetPainter> BY_KIND = new HashMap<>();

    static {
        BY_KIND.put("page", new PagePainter());
        BY_KIND.put("row", new RowPainter());
        BY_KIND.put("column", new ColumnPainter());
        BY_KIND.put("grid", new GridPainter());
        BY_KIND.put("section", new SectionPainter());
        BY_KIND.put("list", new ListPainter());
        BY_KIND.put("divider", new DividerPainter());
        BY_KIND.put("space", new SpacePainter());
        BY_KIND.put("heading", new HeadingPainter());
        BY_KIND.put("text", new TextPainter());
        BY_KIND.put("big", new BigPainter());
        BY_KIND.put("value", new ValuePainter());
        BY_KIND.put("badge", new BadgePainter());
        BY_KIND.put("progress", new ProgressPainter());
        BY_KIND.put("share", new SharePainter());
        BY_KIND.put("meter", new MeterPainter());
        BY_KIND.put("bars", new BarsPainter());
        BY_KIND.put("chart", new ChartPainter());
        BY_KIND.put("item", new ItemPainter());
        BY_KIND.put("face", new FacePainter());
        BY_KIND.put("image", new ImagePainter());
        BY_KIND.put("appicon", new AppIconPainter());
        BY_KIND.put("time", new TimePainter());
        BY_KIND.put("duration", new DurationPainter());
        BY_KIND.put("display", new DisplayPainter());
        BY_KIND.put("video", new VideoPainter());
        BY_KIND.put("button", new ButtonPainter());
        BY_KIND.put("link", new LinkPainter());
        BY_KIND.put("entry", new EntryPainter());
        BY_KIND.put("toggle", new TogglePainter());
        BY_KIND.put("control", new ControlPainter());
        BY_KIND.put("input", new InputPainter());
        BY_KIND.put("slider", new SliderPainter());
        BY_KIND.put("stepper", new StepperPainter());
        BY_KIND.put("choice", new ChoicePainter(false));
        BY_KIND.put("tabs", new ChoicePainter(true));
        BY_KIND.put("pager", new PagerPainter());
        BY_KIND.put("hud", new HudPainter());
        BY_KIND.put("keycap", new KeycapPainter());
    }

    private Painters() {}

    /**
     * The painter of widgets of kind {@code type}.
     *
     * @throws IllegalArgumentException for a kind with none: the tree's check lets none through
     */
    static WidgetPainter of(String type) {
        WidgetPainter painter = BY_KIND.get(type);
        if (painter == null) throw new IllegalArgumentException("there's no painter for ui." + type);
        return painter;
    }

    /** The kinds of {@code kinds} with no painter: none, while the check's kinds and the renderer's agree. */
    static Set<Object> missing(Iterable<?> kinds) {
        Set<Object> missing = new LinkedHashSet<>();
        for (Object kind : kinds) if (!BY_KIND.containsKey(kind)) missing.add(kind);
        return missing;
    }
}
