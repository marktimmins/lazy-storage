package yalter.mousetweaks.api;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Compile-only stand-in for Mouse Tweaks' own annotation (same name, retention and target), so Lazy Storage can use it
 * without depending on Mouse Tweaks. Never packaged: with Mouse Tweaks installed the JVM resolves Mouse Tweaks' class,
 * without it the annotation is simply ignored.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface MouseTweaksDisableWheelTweak {
}
