package com.bethelreport.backend.web;

import com.bethelreport.backend.bethel.services.BethelService;
import com.bethelreport.backend.forms.services.FormService;
import com.bethelreport.backend.invitations.services.InvitationService;
import com.bethelreport.backend.permissions.repositories.PermissionRepository;
import com.bethelreport.backend.permissions.services.PermissionService;
import com.bethelreport.backend.reports.services.ReportService;
import com.bethelreport.backend.users.services.AdmissionService;
import com.bethelreport.backend.reportgeneration.controllers.GenerationController;
import com.bethelreport.backend.reportgeneration.services.GenerationService;
import com.bethelreport.backend.transactions.controllers.TransactionController;
import com.bethelreport.backend.transactions.controllers.TransactionOverviewController;
import com.bethelreport.backend.transactions.services.TransactionService;
import com.bethelreport.backend.users.services.UserService;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import com.bethelreport.backend.bethel.controllers.BethelController;
import com.bethelreport.backend.forms.controllers.FormController;
import com.bethelreport.backend.invitations.controllers.InvitationController;
import com.bethelreport.backend.notifications.controllers.NotificationController;
import com.bethelreport.backend.notifications.services.NotificationService;
import com.bethelreport.backend.permissions.controllers.PermissionController;
import com.bethelreport.backend.permissions.services.AuthorizationService;
import com.bethelreport.backend.reports.controllers.ReportController;
import com.bethelreport.backend.security.config.SecurityConfig;
import com.bethelreport.backend.users.controllers.AdmissionController;
import com.bethelreport.backend.users.controllers.UserController;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@WebMvcTest({BethelController.class, FormController.class, InvitationController.class,
    NotificationController.class, PermissionController.class, ReportController.class,
    AdmissionController.class, UserController.class, GenerationController.class,
    TransactionController.class, TransactionOverviewController.class})
@Import({SecurityConfig.class, AuthorizationService.class})
@MockitoBean(types = {AdmissionService.class, BethelService.class, FormService.class,
    InvitationService.class, NotificationService.class, PermissionService.class,
    ReportService.class, UserService.class, PermissionRepository.class, JwtDecoder.class,
    GenerationService.class, TransactionService.class})
public @interface ControllerSliceTest {
}
