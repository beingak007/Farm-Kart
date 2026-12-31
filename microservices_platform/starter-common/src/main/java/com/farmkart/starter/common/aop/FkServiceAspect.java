package com.farmkart.starter.common.aop;

import com.farmkart.starter.common.exception.BusinessException;
import com.farmkart.starter.common.security.FkCurrentUser;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * Cross-cutting concerns for the service layer, applied to every
 * {@code *ServiceImpl} bean (all services are interface + Impl, so Spring
 * proxies them uniformly):
 *
 * <ul>
 *   <li><b>Observability</b> — every public service call is timed: slow calls
 *       (over {@code farmkart.aop.slow-call-ms}, default 500) log a WARN,
 *       failures log an ERROR with the duration, and when a Micrometer
 *       {@link MeterRegistry} is present each call records a
 *       {@code fk.service.calls} timer tagged by class, method and outcome.</li>
 *   <li><b>Audit</b> — methods marked {@link FkAudit} additionally write one
 *       line to the {@code FK-AUDIT} logger with the business action, the
 *       acting user ({@code FkCurrentUser}) and the outcome.</li>
 * </ul>
 */
@Aspect
@Order(10)
@Component
public class FkServiceAspect {

    private static final Logger log = LoggerFactory.getLogger(FkServiceAspect.class);
    private static final Logger audit = LoggerFactory.getLogger("FK-AUDIT");

    private final ObjectProvider<MeterRegistry> meterRegistry;
    private final long slowCallMs;

    public FkServiceAspect(ObjectProvider<MeterRegistry> meterRegistry,
                           @Value("${farmkart.aop.slow-call-ms:500}") long slowCallMs) {
        this.meterRegistry = meterRegistry;
        this.slowCallMs = slowCallMs;
    }

    @Around("execution(public * com.farmkart..*ServiceImpl.*(..))")
    public Object observeServiceCall(ProceedingJoinPoint pjp) throws Throwable {
        String type = pjp.getSignature().getDeclaringType().getSimpleName();
        String method = pjp.getSignature().getName();
        long start = System.nanoTime();
        try {
            Object result = pjp.proceed();
            long elapsedMs = elapsedMs(start);
            record(type, method, "success", start);
            if (elapsedMs >= slowCallMs) {
                log.warn("SLOW {}.{} took {} ms (threshold {} ms)", type, method, elapsedMs, slowCallMs);
            } else if (log.isDebugEnabled()) {
                log.debug("{}.{} took {} ms", type, method, elapsedMs);
            }
            return result;
        } catch (Throwable t) {
            record(type, method, "error", start);
            if (t instanceof BusinessException) {
                // Expected domain failures (bad credentials, not found, …) are not incidents.
                log.warn("{}.{} rejected after {} ms: {}", type, method, elapsedMs(start), t.toString());
            } else {
                log.error("{}.{} failed after {} ms: {}", type, method, elapsedMs(start), t.toString());
            }
            throw t;
        }
    }

    @Around("@annotation(fkAudit)")
    public Object auditBusinessAction(ProceedingJoinPoint pjp, FkAudit fkAudit) throws Throwable {
        String actor = FkCurrentUser.get()
                .map(a -> a.userId() + (a.userName() != null ? "/" + a.userName() : ""))
                .orElse("anonymous");
        String method = pjp.getSignature().getDeclaringType().getSimpleName()
                + "." + pjp.getSignature().getName();
        long start = System.nanoTime();
        try {
            Object result = pjp.proceed();
            audit.info("action={} actor={} method={} outcome=SUCCESS tookMs={}",
                    fkAudit.action(), actor, method, elapsedMs(start));
            return result;
        } catch (Throwable t) {
            audit.warn("action={} actor={} method={} outcome=FAILED tookMs={} reason={}",
                    fkAudit.action(), actor, method, elapsedMs(start), t.toString());
            throw t;
        }
    }

    private void record(String type, String method, String outcome, long startNanos) {
        MeterRegistry registry = meterRegistry.getIfAvailable();
        if (registry != null) {
            Timer.builder("fk.service.calls")
                    .tag("service", type)
                    .tag("method", method)
                    .tag("outcome", outcome)
                    .register(registry)
                    .record(System.nanoTime() - startNanos, TimeUnit.NANOSECONDS);
        }
    }

    private static long elapsedMs(long startNanos) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
    }
}
