package org.oristool.rospino2;

import org.oristool.eulero.modeling.Activity;
import org.oristool.eulero.modeling.Composite;
import org.oristool.eulero.modeling.Simple;
import org.oristool.eulero.modeling.activitytypes.ActivityEnumType;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class RospinoUtil {

    private RospinoUtil() {
    }

    /** Returns the simple activities that can terminate the given block. */
    public static List<Activity> getTails(Activity activity) {
        return boundary(activity, false);
    }

    /** Returns the simple activities that can start the given block. */
    public static List<Activity> getHeads(Activity activity) {
        return boundary(activity, true);
    }

    private static List<Activity> boundary(Activity activity, boolean heads) {
        Objects.requireNonNull(activity, "Activity cannot be null");
        if (activity instanceof Simple) {
            return List.of(activity);
        }
        if (!(activity instanceof Composite) || activity.activities() == null
                || activity.activities().isEmpty()) {
            throw new IllegalArgumentException("Activity composita vuota o non supportata: " + activity.name());
        }

        List<Activity> children = activity.activities();
        ActivityEnumType type = activity.type();
        if (type == ActivityEnumType.SEQ) {
            return boundary(heads ? children.getFirst() : children.getLast(), heads);
        }
        if (type == ActivityEnumType.XOR || type == ActivityEnumType.AND) {
            List<Activity> result = new ArrayList<>();
            for (Activity child : children) {
                result.addAll(boundary(child, heads));
            }
            return result;
        }
        throw new IllegalArgumentException("Tipo di activity non supportato: " + type);
    }
}
