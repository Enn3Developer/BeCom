package com.enn3developer.becom.gui.phone.widget;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.gui.paint.Paint;
import com.enn3developer.becom.logic.app.AppTree;

/** − value +: its name on the left, the buttons and the value between them on the right (docs/app-api.md §8.4). */
final class StepperPainter implements WidgetPainter {

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        PhoneStyle s = m.style();
        return new Size(max, Math.max(s.row, s.stepperButton + 2 * s.textPad) + 1);
    }

    @Override
    public boolean stretches(AppTree.Node node) {
        return true;
    }

    @Override
    public void place(AppTree.Node node, String at, Box box, Layout.Place p) {
        PhoneStyle s = p.style();
        p.target(node, at, minus(box, s), "-", Layout.Kind.SEND);
        p.target(node, at, plus(box, s), "+", Layout.Kind.SEND);
    }

    private static Box plus(Box box, PhoneStyle s) {
        return new Box(
            box.right() - s.stepperButton,
            box.y() + (box.h() - 1 - s.stepperButton) / 2,
            s.stepperButton,
            s.stepperButton);
    }

    private static Box minus(Box box, PhoneStyle s) {
        Box plus = plus(box, s);
        return new Box(plus.x() - s.stepperValue - s.stepperButton, plus.y(), plus.w(), plus.h());
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        PhoneStyle s = look.style;
        Box minus = minus(box, s);
        Box plus = plus(box, s);
        float ty = s.capitals(box.y(), box.h() - 1, s.body);
        c.text(Paint.fit(c, node.text("text"), s.body, minus.x() - s.gap - box.x()), box.x(), ty, s.body, s.white);
        button(c, minus, "-", look.hovered(node, "-"), s);
        button(c, plus, "+", look.hovered(node, "+"), s);
        Paint.centered(c, ValuePainter.text(node.get("value")), minus.right() + s.stepperValue / 2, ty, s.body, s.text);
        c.rect(box.x(), box.bottom() - 1, box.w(), 1, s.line);
    }

    private static void button(Canvas c, Box b, String label, boolean hovered, PhoneStyle s) {
        Paint.Style plain = Paint.Style.PLAIN;
        Paint.box(
            c,
            b.x(),
            b.y(),
            b.w(),
            b.h(),
            s.bevel,
            hovered ? Paint.brighter(plain.face) : plain.face,
            plain.light,
            plain.dark);
        Paint.centered(c, label, b.x() + b.w() / 2, s.capitals(b.y(), b.h(), s.body), s.body, s.white);
    }
}
