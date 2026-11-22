package org.oristool.rospino2;

import org.junit.jupiter.api.Test;
import org.oristool.eulero.modeling.Activity;
import org.oristool.eulero.modeling.Composite;
import org.oristool.eulero.modeling.Simple;
import org.oristool.eulero.modeling.activitytypes.ActivityEnumType;
import org.oristool.eulero.modeling.stochastictime.UniformTime;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RospinoUtilTest {
    @Test
    void simpleIsBothItsOwnHeadAndTail() {
        Simple leaf = simple("leaf");

        assertSame(leaf, RospinoUtil.getHeads(leaf).getFirst());
        assertSame(leaf, RospinoUtil.getTails(leaf).getFirst());
    }

    @Test
    void sequenceUsesFirstHeadsAndLastTailsAtAnyDepth() {
        Simple a = simple("a"), b = simple("b"), c = simple("c");
        Simple d = simple("d"), e = simple("e"), f = simple("f");
        Composite first = composite(ActivityEnumType.AND, a,
                composite(ActivityEnumType.SEQ, b, c));
        Composite last = composite(ActivityEnumType.XOR,
                composite(ActivityEnumType.SEQ, d, e), f);
        Composite root = composite(ActivityEnumType.SEQ, first, last);

        assertEquals(List.of(a, b), RospinoUtil.getHeads(root));
        assertEquals(List.of(e, f), RospinoUtil.getTails(root));
        assertEquals(List.of(a, c), RospinoUtil.getTails(first));
        assertEquals(List.of(d, f), RospinoUtil.getHeads(last));
    }

    @Test
    void emptyCompositeIsRejected() {
        Composite empty = composite(ActivityEnumType.AND);

        assertThrows(IllegalArgumentException.class, () -> RospinoUtil.getHeads(empty));
        assertThrows(IllegalArgumentException.class, () -> RospinoUtil.getTails(empty));
    }

    private static Simple simple(String name) {
        return new Simple(name, new UniformTime(1, 1));
    }

    private static Composite composite(ActivityEnumType type, Activity... children) {
        Composite result = new Composite();
        result.setEnumType(type);
        result.setActivities(List.of(children));
        return result;
    }
}
