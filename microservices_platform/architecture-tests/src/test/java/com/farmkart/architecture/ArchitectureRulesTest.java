package com.farmkart.architecture;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Build-failing guardrails for the boundaries documented in
 * docs/architecture/DEPENDENCY_ANALYSIS.md, ADR-0003/ADR-0004 and
 * docs/architecture/SERVICE_INTERNAL_STRUCTURE.md.
 *
 * <p>The Phase 1 audit found these boundaries already respected by convention;
 * these rules keep them respected by machine. All rules are strict: the one
 * historical violation (CropController returning a JPA entity) was fixed in
 * Phase 4.
 */
class ArchitectureRulesTest {

    /** Business domain root packages; the core app uses com.farmkart.{rest,service,repository,client}. */
    private static final List<String> DOMAIN_PACKAGES = List.of(
            "com.farmkart.farmer..",
            "com.farmkart.buyer..",
            "com.farmkart.logistics..",
            "com.farmkart.warehouse..",
            "com.farmkart.market_price..",
            "com.farmkart.admin..",
            "com.farmkart.product_catalog..",
            "com.farmkart.reporting..",
            "com.farmkart.ai_advisory..",
            "com.farmkart.notification..",
            "com.farmkart.agent.."
    );

    private static final List<String> CORE_APP_PACKAGES = List.of(
            "com.farmkart.rest..",
            "com.farmkart.service..",
            "com.farmkart.repository..",
            "com.farmkart.client..",
            // The security service is the core app's extracted auth: it shares the
            // user store (com.farmkart.repository), so it sits with the core
            // packages, and no domain module may reach into it.
            "com.farmkart.security.."
    );

    private static JavaClasses farmkartClasses;

    @BeforeAll
    static void importClasses() {
        farmkartClasses = new ClassFileImporter().importPackages("com.farmkart");
    }

    // ── Context boundaries (ADR-0003 / ADR-0006) ────────────────────────────

    @Test
    void domainsDoNotDependOnOtherDomains() {
        for (String domain : DOMAIN_PACKAGES) {
            String[] otherDomains = DOMAIN_PACKAGES.stream()
                    .filter(pkg -> !pkg.equals(domain))
                    .toArray(String[]::new);
            ArchRule rule = noClasses().that().resideInAPackage(domain)
                    .should().dependOnClassesThat().resideInAnyPackage(otherDomains)
                    .because("bounded contexts interact only via contracts, REST or Kafka (ADR-0003/ADR-0006)");
            rule.check(farmkartClasses);
        }
    }

    @Test
    void domainsDoNotDependOnCoreAppInternals() {
        String[] coreInternals = CORE_APP_PACKAGES.toArray(String[]::new);
        for (String domain : DOMAIN_PACKAGES) {
            ArchRule rule = noClasses().that().resideInAPackage(domain)
                    .should().dependOnClassesThat().resideInAnyPackage(coreInternals)
                    .because("domain modules must not reach into the core application's packages");
            rule.check(farmkartClasses);
        }
    }

    // ── Tier rules (DEPENDENCY_ANALYSIS.md §6) ──────────────────────────────

    @Test
    void platformLibrariesDoNotDependOnBusinessCode() {
        String[] businessPackages = concat(DOMAIN_PACKAGES, CORE_APP_PACKAGES, List.of("com.farmkart.framework.."));
        ArchRule rule = noClasses().that()
                .resideInAnyPackage("com.farmkart.starter..", "com.farmkart.common..")
                .should().dependOnClassesThat().resideInAnyPackage(businessPackages)
                .because("platform libraries must stay reusable by every service (DEPENDENCY_ANALYSIS.md §6)");
        rule.check(farmkartClasses);
    }

    @Test
    void contractsStayDependencyFree() {
        ArchRule rule = classes().that().resideInAPackage("com.farmkart.contracts..")
                .should().onlyDependOnClassesThat()
                .resideInAnyPackage("com.farmkart.contracts..", "java..")
                .because("wire contracts must not drag infrastructure into consumers (ADR-0004)");
        rule.check(farmkartClasses);
    }

    // ── Internal layering (SERVICE_INTERNAL_STRUCTURE.md) ───────────────────

    @Test
    void controllersDoNotUseJpaEntities() {
        ArchRule rule = noClasses().that()
                .areAnnotatedWith("org.springframework.web.bind.annotation.RestController")
                .should().dependOnClassesThat().areAnnotatedWith("jakarta.persistence.Entity")
                .because("REST contracts are DTOs from the -client module; entities leaking into "
                        + "controllers freeze the schema into the API (gap G-06)");
        rule.check(farmkartClasses);
    }

    @Test
    void controllersDoNotUseRepositories() {
        ArchRule rule = noClasses().that()
                .areAnnotatedWith("org.springframework.web.bind.annotation.RestController")
                .should().dependOnClassesThat().resideInAnyPackage(repositoryPackages())
                .because("controllers go through the service layer, never straight to persistence");
        rule.check(farmkartClasses);
    }

    @Test
    void servicesDoNotDependOnRestLayer() {
        for (String domain : DOMAIN_PACKAGES) {
            String servicePkg = domain.replace("..", ".service..");
            String restPkg = domain.replace("..", ".rest..");
            ArchRule rule = noClasses().that().resideInAPackage(servicePkg)
                    .should().dependOnClassesThat().resideInAPackage(restPkg)
                    .because("dependencies point inward: rest -> service, never service -> rest");
            rule.check(farmkartClasses);
        }
    }

    @Test
    void kafkaPublishingGoesThroughThePlatformPublisher() {
        ArchRule rule = noClasses().that().resideOutsideOfPackage("com.farmkart.starter.common..")
                .should().dependOnClassesThat().haveFullyQualifiedName("org.springframework.kafka.core.KafkaTemplate")
                .because("business code publishes via DomainEventPublisher (transactional outbox, event headers); "
                        + "only the platform library touches KafkaTemplate directly (ADR-0006, Phase 6)");
        rule.check(farmkartClasses);
    }

    @Test
    void httpClientsAreNeverBuiltWithoutTimeouts() {
        ArchRule rule = noClasses()
                .should().callConstructor(org.springframework.web.client.RestTemplate.class)
                .orShould().callMethod(org.springframework.web.client.RestClient.class, "create")
                .because("a bare RestTemplate/RestClient has unbounded timeouts (ADR-0008): inject a client "
                        + "built with explicit connect/read timeouts (RestTemplateBuilder or RestClient.builder)");
        rule.check(farmkartClasses);
    }

    @Test
    void controllersStayUnderTheVersionedApiPrefix() {
        ArchRule rule = classes().that()
                .areAnnotatedWith(org.springframework.web.bind.annotation.RestController.class)
                .should(new com.tngtech.archunit.lang.ArchCondition<com.tngtech.archunit.core.domain.JavaClass>(
                        "declare a class-level @RequestMapping under /api/v1") {
                    @Override
                    public void check(com.tngtech.archunit.core.domain.JavaClass clazz,
                                      com.tngtech.archunit.lang.ConditionEvents events) {
                        var mapping = clazz.tryGetAnnotationOfType(
                                org.springframework.web.bind.annotation.RequestMapping.class);
                        boolean ok = mapping.isPresent()
                                && java.util.Arrays.stream(mapping.get().value())
                                        .anyMatch(path -> path.startsWith("/api/v1"));
                        if (!ok) {
                            events.add(com.tngtech.archunit.lang.SimpleConditionEvent.violated(clazz,
                                    clazz.getName() + " is a @RestController outside /api/v1"));
                        }
                    }
                })
                .because("the JWT role registry authorizes by /api/v1 path (ADR-0010): an endpoint outside it "
                        + "would bypass RBAC, so every controller must live under the versioned prefix");
        rule.check(farmkartClasses);
    }

    @Test
    void repositoriesDoNotDependOnServiceLayer() {
        for (String domain : DOMAIN_PACKAGES) {
            String repositoryPkg = domain.replace("..", ".repository..");
            String servicePkg = domain.replace("..", ".service..");
            ArchRule rule = noClasses().that().resideInAPackage(repositoryPkg)
                    .should().dependOnClassesThat().resideInAPackage(servicePkg)
                    .because("dependencies point inward: service -> repository, never repository -> service");
            rule.check(farmkartClasses);
        }
    }

    private static String[] repositoryPackages() {
        return java.util.stream.Stream.concat(
                        DOMAIN_PACKAGES.stream().map(pkg -> pkg.replace("..", ".repository..")),
                        java.util.stream.Stream.of("com.farmkart.repository.."))
                .toArray(String[]::new);
    }

    private static String[] concat(List<String> first, List<String> second, List<String> third) {
        return java.util.stream.Stream.of(first, second, third)
                .flatMap(List::stream)
                .toArray(String[]::new);
    }
}
