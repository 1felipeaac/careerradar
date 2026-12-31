package com.careerradar.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

@AnalyzeClasses(
        packages = "com.careerradar",
        importOptions = ImportOption.DoNotIncludeTests.class
)
class ArchitectureRulesTest {

    @ArchTest
    static final ArchRule domainMustNotDependOnSpring = noClasses()
            .that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "org.springframework.."
            )
            .because("Hexagonal/Clean DDD requires pure Java domain with zero Spring dependencies");

    @ArchTest
    static final ArchRule domainMustNotDependOnJpaOrHibernate = noClasses()
            .that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "jakarta.persistence..",
                    "javax.persistence..",
                    "org.hibernate.."
            )
            .because("Domain models must remain decoupled from JPA/ORM persistence annotations and types");

    @ArchTest
    static final ArchRule domainMustNotDependOnJackson = noClasses()
            .that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "com.fasterxml.jackson.."
            )
            .because("Domain models must remain decoupled from Jackson serialization concerns");

    @ArchTest
    static final ArchRule domainMustNotDependOnExternalSdks = noClasses()
            .that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "software.amazon.awssdk..",
                    "io.github.resilience4j..",
                    "net.javacrumbs.shedlock..",
                    "io.swagger..",
                    "org.springdoc..",
                    "org.slf4j.."
            )
            .because("Domain must not import external SDKs or infrastructure libraries");

    @ArchTest
    static final ArchRule domainMustNotDependOnApplicationOrInfrastructure = noClasses()
            .that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "..application..",
                    "..infrastructure.."
            )
            .because("Domain is the innermost hexagonal ring and cannot depend on outer layers");

    @ArchTest
    static final ArchRule applicationMustNotDependOnInfrastructure = noClasses()
            .that().resideInAPackage("..application..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "..infrastructure.."
            )
            .allowEmptyShould(true)
            .because("Application layer must depend only on domain ports, never on infrastructure adapters");

    @ArchTest
    static final ArchRule noFieldInjectionAnywhere = fields()
            .should().notBeAnnotatedWith(Autowired.class)
            .allowEmptyShould(true)
            .because("Constructor injection is mandatory per CareerRadar Engineering Rules");

    @ArchTest
    static final ArchRule noTransactionalInInboundWebAdapters = methods()
            .that().areDeclaredInClassesThat().resideInAPackage("..infrastructure.adapter.in.web..")
            .should().notBeAnnotatedWith(Transactional.class)
            .allowEmptyShould(true)
            .because("@Transactional is allowed only in the application layer, never in Controllers");
}
