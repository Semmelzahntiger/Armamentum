package util;

import net.neoforged.fml.ModList;
import net.neoforged.neoforgespi.language.ModFileScanData;
import org.objectweb.asm.Type;

import java.lang.annotation.ElementType;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

// I let Claude write that Annotation Logger.
public class DevAnnotationReporter {
    public static void logWorkInProgress(String modId) {
        Type wipType = Type.getType(WorkInProgress.class);

        List<ModFileScanData.AnnotationData> hits = ModList.get()
                .getModFileById(modId).getFile().getScanResult()
                .getAnnotations().stream()
                .filter(a -> a.annotationType().equals(wipType))
                .toList();

        if (hits.isEmpty()) return;

        LogUtil.getLogger().warn("{} element(s) marked @WorkInProgress:", hits.size());
        for (ModFileScanData.AnnotationData a : hits) {
            Object raw = a.annotationData().get("value");          // missing if no message was written
            String message = raw instanceof String s ? s : "";
            String kind = kindOf(a.targetType());
            String where = describe(a);

            if (message.isEmpty()) {
                LogUtil.getLogger().warn("[{}] {}", kind, where);
            } else {
                LogUtil.getLogger().warn("[{}] {} - {}", kind, where, message);
            }
        }
    }
    public static void logTemporary(String modId) {
        Type temporaryType = Type.getType(Temporary.class);

        List<ModFileScanData.AnnotationData> hits = ModList.get()
                .getModFileById(modId).getFile().getScanResult()
                .getAnnotations().stream()
                .filter(a -> a.annotationType().equals(temporaryType))
                .toList();

        if (hits.isEmpty()) return;

        LogUtil.getLogger().warn("{} element(s) marked @Temporary:", hits.size());
        for (ModFileScanData.AnnotationData a : hits) {
            LogUtil.getLogger().warn("[{}] {} marked as Temporary", kindOf(a.targetType()), describe(a));
        }
    }

    private static String kindOf(ElementType type) {
        return switch (type) {
            case TYPE -> "class";
            case METHOD -> "method";
            case FIELD -> "field";
            default -> type.name().toLowerCase();
        };
    }

    private static String describe(ModFileScanData.AnnotationData a) {
        String className = a.clazz().getClassName();             // e.g. com.semmelzahntiger.arms.Foo
        return switch (a.targetType()) {
            case TYPE -> className;
            case FIELD -> className + "#" + a.memberName();
            case METHOD -> className + "#" + prettyMethod(a.memberName());
            default -> className + "#" + a.memberName();
        };
    }

    /** "tick(Lnet/minecraft/world/phys/Vec3;I)V" → "tick(Vec3, int)" */
    private static String prettyMethod(String member) {
        int paren = member.indexOf('(');
        if (paren < 0) return member;
        String name = member.substring(0, paren);
        String params = Arrays.stream(Type.getArgumentTypes(member.substring(paren)))
                .map(t -> {
                    String n = t.getClassName();
                    return n.substring(n.lastIndexOf('.') + 1);
                })
                .collect(Collectors.joining(", "));
        return name + "(" + params + ")";
    }
}
