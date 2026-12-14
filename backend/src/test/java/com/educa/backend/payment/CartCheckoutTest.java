package com.educa.backend.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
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

import com.educa.backend.user.RoleName;
import com.educa.backend.user.RoleRepository;
import com.educa.backend.user.User;
import com.educa.backend.user.UserRepository;
import com.jayway.jsonpath.JsonPath;

/** Panier : un seul paiement Stripe (simulé) pour plusieurs cours, puis une facture par cours. */
// Surcharge autorisée : le repli DisabledPaymentGateway est remplacé par un StripePaymentGateway simulé
@SpringBootTest(properties = "spring.main.allow-bean-definition-overriding=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class CartCheckoutTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @MockitoBean(name = "stripeGateway")
    private StripePaymentGateway stripe;

    private String prof;
    private String eleve;

    @BeforeEach
    void comptes() throws Exception {
        register("cart-prof@example.com");
        User user = userRepository.findByEmailIgnoreCase("cart-prof@example.com").orElseThrow();
        user.getRoles().add(roleRepository.findByName(RoleName.INSTRUCTOR).orElseThrow());
        userRepository.save(user);
        prof = login("cart-prof@example.com");
        register("cart-eleve@example.com");
        eleve = login("cart-eleve@example.com");
    }

    @Test
    void panier_paye_en_une_fois_donne_acces_a_chaque_cours_avec_une_facture_chacun() throws Exception {
        long a = course("Cours A", "29.99");
        long b = course("Cours B", "10.00");
        when(stripe.startCheckout(any(), any(), any(), eq("/cart"))).thenAnswer(call -> {
            List<PaymentGateway.CheckoutItem> items = call.getArgument(2);
            return new PaymentGateway.CheckoutResult("https://stripe.test/pay", "cs_cart_1",
                    items.stream().map(PaymentGateway.CheckoutItem::amount).toList(), "EUR");
        });
        when(stripe.parseWebhook(any(), any()))
                .thenReturn(new StripePaymentGateway.StripeEventResult("checkout.session.completed", "cs_cart_1"));

        // Un cours présent deux fois n'est facturé qu'une fois
        checkout(a + "," + b + "," + a).andExpect(status().isOk())
                .andExpect(jsonPath("$.checkoutUrl").value("https://stripe.test/pay"));
        enroll(a).andExpect(status().isPaymentRequired());

        // Stripe peut envoyer deux fois la même confirmation : pas de seconde facture
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/api/v1/payments/webhooks/stripe").header("Stripe-Signature", "s").content("{}"))
                    .andExpect(status().isOk());
        }

        String invoices = mvc.perform(get("/api/v1/payments/me").header("Authorization", "Bearer " + eleve))
                .andExpect(jsonPath("$", hasSize(2)))
                .andReturn().getResponse().getContentAsString();
        List<String> numbers = JsonPath.read(invoices, "$[*].invoiceNumber");
        assertThat(numbers).doesNotHaveDuplicates().doesNotContainNull();
        List<Number> amounts = JsonPath.read(invoices, "$[*].amount");
        assertThat(amounts).extracting(n -> new BigDecimal(n.toString()).setScale(2))
                .containsExactlyInAnyOrder(new BigDecimal("29.99"), new BigDecimal("10.00"));
        enroll(a).andExpect(status().isCreated());
        enroll(b).andExpect(status().isCreated());

        // Un cours déjà acheté n'est pas facturé une seconde fois
        checkout(String.valueOf(a)).andExpect(status().isConflict());
    }

    @Test
    void panier_refuse_s_il_est_vide_gratuit_ou_sans_connexion() throws Exception {
        long paid = course("Payant", "10.00");
        long free = course("Gratuit", "0");
        checkout("").andExpect(status().isBadRequest());
        checkout(paid + "," + free).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/cart/checkout").contentType(APPLICATION_JSON)
                        .content("{\"courseIds\":[" + paid + "],\"provider\":\"STRIPE\"}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(stripe);
    }

    @Test
    void catalogue_limite_aux_cours_du_panier() throws Exception {
        long a = course("Dans le panier", "10.00");
        course("Ailleurs", "10.00");
        mvc.perform(get("/api/v1/courses?ids=" + a))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(a));
    }

    // ---------- helpers ----------

    private org.springframework.test.web.servlet.ResultActions checkout(String ids) throws Exception {
        return mvc.perform(post("/api/v1/cart/checkout").header("Authorization", "Bearer " + eleve)
                .contentType(APPLICATION_JSON).content("{\"courseIds\":[" + ids + "],\"provider\":\"STRIPE\"}"));
    }

    private org.springframework.test.web.servlet.ResultActions enroll(long id) throws Exception {
        return mvc.perform(post("/api/v1/courses/" + id + "/enroll").header("Authorization", "Bearer " + eleve));
    }

    private long course(String title, String price) throws Exception {
        String body = mvc.perform(post("/api/v1/courses").header("Authorization", "Bearer " + prof)
                        .contentType(APPLICATION_JSON)
                        .content("{\"title\":\"" + title + "\",\"language\":\"fr\",\"price\":" + price + "}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(body, "$.id")).longValue();
        mvc.perform(post("/api/v1/courses/" + id + "/publish").header("Authorization", "Bearer " + prof))
                .andExpect(status().isOk());
        return id;
    }

    private void register(String email) throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(APPLICATION_JSON).content(
                        "{\"email\":\"" + email + "\",\"password\":\"password123\",\"fullName\":\"Test\"}"))
                .andExpect(status().isCreated());
    }

    private String login(String email) throws Exception {
        return JsonPath.read(mvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON).content(
                        "{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andReturn().getResponse().getContentAsString(), "$.accessToken");
    }
}
