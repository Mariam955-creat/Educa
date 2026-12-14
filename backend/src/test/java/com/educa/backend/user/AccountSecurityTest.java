package com.educa.backend.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

/** Sécurité du compte : déconnexion des autres appareils, clôture de son propre compte. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AccountSecurityTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Test
    void deconnecter_les_autres_appareils_garde_la_session_courante() throws Exception {
        register("secu-sessions@example.com");
        String other = login("secu-sessions@example.com");
        String current = login("secu-sessions@example.com");

        call("/me/sessions/revoke-others", current, "{\"refreshToken\":\"" + refreshOf(current) + "\"}")
                .andExpect(status().isNoContent());

        refresh(refreshOf(other)).andExpect(status().isUnauthorized());
        refresh(refreshOf(current)).andExpect(status().isOk());
    }

    @Test
    void cloturer_son_compte_exige_le_mot_de_passe_et_bloque_la_connexion() throws Exception {
        register("secu-cloture@example.com");
        String session = login("secu-cloture@example.com");

        call("/me/close", session, "{\"password\":\"mauvais123\"}").andExpect(status().isBadRequest());
        call("/me/close", session, "{\"password\":\"password123\"}").andExpect(status().isNoContent());

        assertThat(userRepository.findByEmailIgnoreCase("secu-cloture@example.com").orElseThrow().getDeletedAt())
                .isNotNull();
        refresh(refreshOf(session)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON)
                        .content("{\"email\":\"secu-cloture@example.com\",\"password\":\"password123\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void un_admin_ne_cloture_pas_son_propre_compte() throws Exception {
        register("secu-admin@example.com");
        User admin = userRepository.findByEmailIgnoreCase("secu-admin@example.com").orElseThrow();
        admin.getRoles().add(roleRepository.findByName(RoleName.ADMIN).orElseThrow());
        userRepository.save(admin);

        call("/me/close", login("secu-admin@example.com"), "{\"password\":\"password123\"}")
                .andExpect(status().isConflict());
    }

    private void register(String email) throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\",\"fullName\":\"Test\"}"))
                .andExpect(status().isCreated());
    }

    private String login(String email) throws Exception {
        return mvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private static String refreshOf(String session) {
        return JsonPath.read(session, "$.refreshToken");
    }

    private ResultActions refresh(String token) throws Exception {
        return mvc.perform(post("/api/v1/auth/refresh").contentType(APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + token + "\"}"));
    }

    private ResultActions call(String path, String session, String body) throws Exception {
        String token = JsonPath.read(session, "$.accessToken");
        return mvc.perform(post("/api/v1/auth" + path).header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON).content(body));
    }
}
