package com.example.quiz.architecture;

import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Границы пакетов домена вопросов
 *
 * <p>Правила фиксируют направление зависимостей между слоями: web-слой не
 * знает репозитории и JPA-сущности, сущности не знают сервисы, admin- и
 * public-DTO не смешиваются.
 */
@AnalyzeClasses(packages = "com.example.quiz.content.question")
class QuestionArchitectureTest {

    @ArchTest
    static final ArchRule controllers_do_not_depend_on_repositories =
            noClasses()
                    .that().resideInAPackage("..question.controller..")
                    .should().dependOnClassesThat().resideInAPackage("..question.repository..");

    @ArchTest
    static final ArchRule controllers_do_not_depend_on_entities =
            noClasses()
                    .that().resideInAPackage("..question.controller..")
                    .should().dependOnClassesThat().resideInAPackage("..question.entity..");

    @ArchTest
    static final ArchRule admin_dto_does_not_depend_on_public_dto =
            noClasses()
                    .that().resideInAPackage("..question.dto.admin..")
                    .should().dependOnClassesThat().resideInAPackage("..question.dto.publicapi..");

    @ArchTest
    static final ArchRule public_dto_does_not_depend_on_admin_dto =
            noClasses()
                    .that().resideInAPackage("..question.dto.publicapi..")
                    .should().dependOnClassesThat().resideInAPackage("..question.dto.admin..");

    @ArchTest
    static final ArchRule entities_do_not_depend_on_services_or_web =
            noClasses()
                    .that().resideInAPackage("..question.entity..")
                    .should().dependOnClassesThat().resideInAnyPackage(
                            "..question.service..",
                            "..question.controller..",
                            "..question.repository..",
                            "..question.validation..",
                            "..question.policy..");

    @ArchTest
    static final ArchRule validation_does_not_depend_on_web_or_repositories =
            noClasses()
                    .that().resideInAPackage("..question.validation..")
                    .should().dependOnClassesThat().resideInAnyPackage(
                            "..question.controller..",
                            "..question.repository..");

    @ArchTest
    static final ArchRule services_do_not_depend_on_controllers =
            noClasses()
                    .that().resideInAPackage("..question.service..")
                    .should().dependOnClassesThat().resideInAPackage("..question.controller..");

    @ArchTest
    static final ArchRule question_package_does_not_depend_on_import_package =
            noClasses()
                    .that().resideInAPackage("..content.question..")
                    .should().dependOnClassesThat().resideInAPackage("..content.imports..");
}
