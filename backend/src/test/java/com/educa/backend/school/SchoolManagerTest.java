package com.educa.backend.school;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.educa.backend.payment.PaymentGateway;
import com.educa.backend.payment.StripePaymentGateway;
import com.educa.backend.user.RoleName;
import com.educa.backend.user.RoleRepository;
import com.educa.backend.user.User;
import com.educa.backend.user.UserRepository;
import com.jayway.jsonpath.JsonPath;

/** Module école, étape 2 : inscription d'une école par son gestionnaire, essai gratuit, paiement d'une formule. */
// Surcharge autorisée : le repli DisabledPaymentGateway est remplacé par un StripePaymentGateway simulé
@SpringBootTest(properties = "spring.main.allow-bean-definition-overriding=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SchoolManagerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @MockitoBean(name = "stripeGateway")
    private StripePaymentGateway stripe;

    private String suffix;

    @BeforeEach
    void setUp() {
        String nano = String.valueOf(System.nanoTime());
        suffix = nano.substring(nano.length() - 7);
    }

    @Test
    void un_utilisateur_inscrit_son_ecole_et_en_devient_le_gestionnaire() throws Exception {
        Tokens user = account("mgr-reg-" + suffix, null);
        mvc.perform(get("/api/v1/me/school").header("Authorization", "Bearer " + user.access()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/me/school").contentType(APPLICATION_JSON).content(school("R" + suffix)))
                .andExpect(status().isUnauthorized());

        mvc.perform(post("/api/v1/me/school").header("Authorization", "Bearer " + user.access())
                        .contentType(APPLICATION_JSON).content(school("R" + suffix)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.school.code").value("R" + suffix))
                .andExpect(jsonPath("$.school.managerEmail").value("mgr-reg-" + suffix + "@example.com"))
                .andExpect(jsonPath("$.school.currentLicense").doesNotExist())
                .andExpect(jsonPath("$.trialAvailable").value(true));

        // Le rôle SCHOOL_ADMIN apparaît dans le jeton rafraîchi
        String access = refresh(user.refresh());
        mvc.perform(get("/api/v1/me/school").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.school.name").value("École " + "R" + suffix));
        mvc.perform(patch("/api/v1/me/school").header("Authorization", "Bearer " + access)
                        .contentType(APPLICATION_JSON).content("{\"city\":\"Thiès\",\"status\":\"SUSPENDED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.school.city").value("Thiès"))
                .andExpect(jsonPath("$.school.status").value("ACTIVE"));

        // Une seule école par gestionnaire ; code déjà pris
        mvc.perform(post("/api/v1/me/school").header("Authorization", "Bearer " + access)
                        .contentType(APPLICATION_JSON).content(school("S" + suffix)))
                .andExpect(status().isConflict());
        Tokens other = account("mgr-reg2-" + suffix, null);
        mvc.perform(post("/api/v1/me/school").header("Authorization", "Bearer " + other.access())
                        .contentType(APPLICATION_JSON).content(school("R" + suffix)))
                .andExpect(status().isConflict());
    }

    @Test
    void essai_gratuit_une_seule_fois() throws Exception {
        String manager = manager("mgr-trial-" + suffix, "T" + suffix);
        mvc.perform(post("/api/v1/me/school/trial").header("Authorization", "Bearer " + manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trialAvailable").value(false))
                .andExpect(jsonPath("$.school.currentLicense.planCode").value("TRIAL"))
                .andExpect(jsonPath("$.school.currentLicense.seats").value(20))
                .andExpect(jsonPath("$.school.currentLicense.source").value("TRIAL"))
                .andExpect(jsonPath("$.school.currentLicense.price").value(0));
        mvc.perform(post("/api/v1/me/school/trial").header("Authorization", "Bearer " + manager))
                .andExpect(status().isConflict());
    }

    @Test
    void paiement_dune_formule_cree_une_licence_et_une_facture() throws Exception {
        String manager = manager("mgr-pay-" + suffix, "P" + suffix);
        when(stripe.startCheckout(any(), any(), any(), eq("/my-school"))).thenAnswer(call -> {
            List<PaymentGateway.CheckoutItem> items = call.getArgument(2);
            return new PaymentGateway.CheckoutResult("https://stripe.test/school", "cs_school_" + suffix,
                    items.stream().map(PaymentGateway.CheckoutItem::amount).toList(), "EUR");
        });
        when(stripe.parseWebhook(any(), any())).thenReturn(
                new StripePaymentGateway.StripeEventResult("checkout.session.completed", "cs_school_" + suffix));

        mvc.perform(post("/api/v1/me/school/checkout").header("Authorization", "Bearer " + manager)
                        .contentType(APPLICATION_JSON).content("{\"planCode\":\"TRIAL\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/me/school/checkout").header("Authorization", "Bearer " + manager)
                        .contentType(APPLICATION_JSON).content("{\"planCode\":\"CLASS\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checkoutUrl").value("https://stripe.test/school"));
        mvc.perform(get("/api/v1/me/school").header("Authorization", "Bearer " + manager))
                .andExpect(jsonPath("$.school.currentLicense").doesNotExist());

        // Stripe peut envoyer deux fois la même confirmation : une seule licence
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/api/v1/payments/webhooks/stripe").header("Stripe-Signature", "s").content("{}"))
                    .andExpect(status().isOk());
        }
        mvc.perform(get("/api/v1/me/school").header("Authorization", "Bearer " + manager))
                .andExpect(jsonPath("$.school.licenses", hasSize(1)))
                .andExpect(jsonPath("$.school.currentLicense.planCode").value("CLASS"))
                .andExpect(jsonPath("$.school.currentLicense.seats").value(50))
                .andExpect(jsonPath("$.school.currentLicense.source").value("PAYMENT"))
                .andExpect(jsonPath("$.school.currentLicense.price").value(149.0))
                // Une école qui a déjà eu une licence n'a plus droit à l'essai
                .andExpect(jsonPath("$.trialAvailable").value(false));

        String invoices = mvc.perform(get("/api/v1/payments/me").header("Authorization", "Bearer " + manager))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].kind").value("SCHOOL_LICENSE"))
                .andExpect(jsonPath("$[0].courseTitle").value("École P" + suffix))
                .andReturn().getResponse().getContentAsString();
        Number paymentId = JsonPath.read(invoices, "$[0].id");
        mvc.perform(get("/api/v1/payments/" + paymentId + "/invoice/download")
                        .header("Authorization", "Bearer " + manager))
                .andExpect(status().isOk());
    }

    @Test
    void un_seul_paiement_ouvert_par_ecole() throws Exception {
        String manager = manager("mgr-once-" + suffix, "O" + suffix);
        java.util.concurrent.atomic.AtomicInteger n = new java.util.concurrent.atomic.AtomicInteger();
        when(stripe.startCheckout(any(), any(), any(), eq("/my-school"))).thenAnswer(call -> {
            List<PaymentGateway.CheckoutItem> items = call.getArgument(2);
            return new PaymentGateway.CheckoutResult("https://stripe.test/school", "cs_once_" + suffix + "_" + n.incrementAndGet(),
                    items.stream().map(PaymentGateway.CheckoutItem::amount).toList(), "EUR");
        });
        // 1er paiement abandonné : sa session est annulée chez Stripe quand on en ouvre une autre
        when(stripe.cancelCheckout("cs_once_" + suffix + "_1")).thenReturn(true);
        checkout(manager, "CLASS").andExpect(status().isOk());
        checkout(manager, "CLASS").andExpect(status().isOk());
        verify(stripe).cancelCheckout("cs_once_" + suffix + "_1");

        // 2e session déjà payée (confirmation pas encore reçue) : pas de troisième paiement
        when(stripe.cancelCheckout("cs_once_" + suffix + "_2")).thenReturn(false);
        checkout(manager, "CLASS").andExpect(status().isConflict());
    }

    @Test
    void pendant_une_licence_seule_une_formule_superieure_peut_etre_achetee() throws Exception {
        String manager = manager("mgr-up-" + suffix, "U" + suffix);
        java.util.concurrent.atomic.AtomicInteger n = new java.util.concurrent.atomic.AtomicInteger();
        when(stripe.startCheckout(any(), any(), any(), eq("/my-school"))).thenAnswer(call -> {
            List<PaymentGateway.CheckoutItem> items = call.getArgument(2);
            return new PaymentGateway.CheckoutResult("https://stripe.test/school", "cs_up_" + suffix + "_" + n.incrementAndGet(),
                    items.stream().map(PaymentGateway.CheckoutItem::amount).toList(), "EUR");
        });
        when(stripe.cancelCheckout(any())).thenReturn(true);

        // licence Établissement (200 places) payée
        checkout(manager, "SCHOOL").andExpect(status().isOk());
        when(stripe.parseWebhook(any(), any())).thenReturn(
                new StripePaymentGateway.StripeEventResult("checkout.session.completed", "cs_up_" + suffix + "_1"));
        mvc.perform(post("/api/v1/payments/webhooks/stripe").header("Stripe-Signature", "s").content("{}"))
                .andExpect(status().isOk());

        // même formule ou formule inférieure : refusées
        checkout(manager, "SCHOOL").andExpect(status().isConflict());
        checkout(manager, "CLASS").andExpect(status().isConflict());

        // formule supérieure : acceptée, et elle s'applique tout de suite
        checkout(manager, "CAMPUS").andExpect(status().isOk());
        when(stripe.parseWebhook(any(), any())).thenReturn(
                new StripePaymentGateway.StripeEventResult("checkout.session.completed", "cs_up_" + suffix + "_2"));
        mvc.perform(post("/api/v1/payments/webhooks/stripe").header("Stripe-Signature", "s").content("{}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/me/school").header("Authorization", "Bearer " + manager))
                .andExpect(jsonPath("$.school.licenses", hasSize(2)))
                .andExpect(jsonPath("$.school.currentLicense.planCode").value("CAMPUS"))
                .andExpect(jsonPath("$.school.currentLicense.seats").value(1000));
        mvc.perform(get("/api/v1/payments/me").header("Authorization", "Bearer " + manager))
                .andExpect(jsonPath("$", hasSize(2)));
    }

    private org.springframework.test.web.servlet.ResultActions checkout(String token, String plan) throws Exception {
        return mvc.perform(post("/api/v1/me/school/checkout").header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON).content("{\"planCode\":\"" + plan + "\"}"));
    }

    @Test
    void ladmin_designe_le_gestionnaire_et_peut_suspendre_lecole() throws Exception {
        String admin = account("adm-mgr-" + suffix, RoleName.ADMIN).access();
        long schoolId = createSchool(admin, "A" + suffix);
        long otherId = createSchool(admin, "B" + suffix);
        Tokens future = account("mgr-adm-" + suffix, null);

        mvc.perform(put("/api/v1/admin/schools/" + schoolId + "/manager").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"email\":\"inconnu-" + suffix + "@example.com\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/admin/schools/" + schoolId + "/manager")
                        .header("Authorization", "Bearer " + future.access())
                        .contentType(APPLICATION_JSON).content("{\"email\":\"mgr-adm-" + suffix + "@example.com\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/v1/admin/schools/" + schoolId + "/manager").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"email\":\"mgr-adm-" + suffix + "@example.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.managerName").value("Test mgr-adm-" + suffix));
        mvc.perform(put("/api/v1/admin/schools/" + otherId + "/manager").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"email\":\"mgr-adm-" + suffix + "@example.com\"}"))
                .andExpect(status().isConflict());

        String manager = refresh(future.refresh());
        mvc.perform(get("/api/v1/me/school").header("Authorization", "Bearer " + manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.school.id").value(schoolId));

        // École suspendue : ni essai ni paiement
        mvc.perform(patch("/api/v1/admin/schools/" + schoolId).header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"status\":\"SUSPENDED\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/me/school/trial").header("Authorization", "Bearer " + manager))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/v1/me/school/checkout").header("Authorization", "Bearer " + manager)
                        .contentType(APPLICATION_JSON).content("{\"planCode\":\"CLASS\"}"))
                .andExpect(status().isConflict());
    }

    // ---------- outils ----------

    private record Tokens(String access, String refresh) {
    }

    private static String school(String code) {
        return "{\"name\":\"École " + code + "\",\"code\":\"" + code + "\",\"city\":\"Dakar\",\"country\":\"Sénégal\"}";
    }

    /** Compte qui a inscrit son école ; renvoie un jeton portant le rôle SCHOOL_ADMIN. */
    private String manager(String name, String code) throws Exception {
        Tokens user = account(name, null);
        mvc.perform(post("/api/v1/me/school").header("Authorization", "Bearer " + user.access())
                        .contentType(APPLICATION_JSON).content(school(code)))
                .andExpect(status().isCreated());
        return refresh(user.refresh());
    }

    private long createSchool(String admin, String code) throws Exception {
        String body = mvc.perform(post("/api/v1/admin/schools").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content(school(code)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private String refresh(String refreshToken) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/refresh").contentType(APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.accessToken");
    }

    private Tokens account(String name, RoleName role) throws Exception {
        String email = name + "@example.com";
        mvc.perform(post("/api/v1/auth/register").contentType(APPLICATION_JSON).content(
                        "{\"email\":\"" + email + "\",\"password\":\"password123\",\"fullName\":\"Test " + name + "\"}"))
                .andExpect(status().isCreated());
        if (role != null) {
            User user = userRepository.findByEmailIgnoreCase(email).orElseThrow();
            user.getRoles().add(roleRepository.findByName(role).orElseThrow());
            userRepository.save(user);
        }
        String body = mvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON).content(
                        "{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andReturn().getResponse().getContentAsString();
        return new Tokens(JsonPath.read(body, "$.accessToken"), JsonPath.read(body, "$.refreshToken"));
    }
}
