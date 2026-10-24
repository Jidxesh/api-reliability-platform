package dev.jidnesh.arp.config;

import org.springframework.context.annotation.Conditional;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Registers the annotated bean only when {@code arp.role} includes the given role.
 * {@code arp.role} is a comma-separated list of {@code api}, {@code worker}, {@code processor}, or {@code all}.
 */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Conditional(OnRoleCondition.class)
public @interface ConditionalOnRole {

    String API = "api";
    String WORKER = "worker";
    String PROCESSOR = "processor";

    String value();
}
