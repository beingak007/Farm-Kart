package com.farmkart.starter.common.aop;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a service method as a business action worth an audit trail entry.
 * {@link FkServiceAspect} writes one line per call to the dedicated
 * {@code FK-AUDIT} logger: the action, who acted (from {@code FkCurrentUser},
 * or {@code anonymous} on schedulers/public endpoints), the outcome and the
 * duration. Put it on the {@code *ServiceImpl} method, where the logic lives.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface FkAudit {

    /** The business action, e.g. {@code USER_LOGIN} or {@code ORDER_PLACE}. */
    String action();
}
