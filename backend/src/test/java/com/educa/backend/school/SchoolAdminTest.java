package com.educa.backend.school;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.educa.backend.user.RoleName;
import com.educa.backend.user.RoleRepository;
import com.educa.backend.user.User;
import com.educa.backend.user.UserRepository;
import com.jayway.jsonpath.JsonPath;

/** Module école, étape 1 : formules, écoles, licences saisies par l'admin, niveaux scolaires, droits d'accès. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SchoolAdminTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    private String suffix;

    @BeforeEach
    void setUp() {
        String nano = String.valueOf(System.nanoTime());
        suffix = nano.substring(nano.length() - 8);
    }

    @Test
    void formules_publiques_et_modifiables_par_l_admin() throws Exception {
        mvc.perform(get("/api/v1/license-plans"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.code == 'TRIAL')].trial").value(true))
                .andExpect(jsonPath("$[?(@.code == 'CLASS')].seats").value(50))
                .andExpect(jsonPath("$[?(@.code == 'CAMPUS')].seats").value(1000));

        String admin = tokenWithRole("adm-plan-" + suffix, RoleName.ADMIN);
        String learner = tokenWithRole("lea-plan-" + suffix, null);
        mvc.perform(patch("/api/v1/admin/license-plans/CLASS").header("Authorization", "Bearer " + learner)
                        .contentType(APPLICATION_JSON).content("{\"price\":150}"))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/admin/license-plans/CLASS").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"price\":-1}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/v1/admin/license-plans/class").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"price\":159.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.price").value(159.00));
        // Remise en état pour les autres tests
        mvc.perform(patch("/api/v1/admin/license-plans/CLASS").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"price\":149.00}"))
                .andExpect(status().isOk());
        mvc.perform(patch("/api/v1/admin/license-plans/INCONNU").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"price\":1}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void creation_et_recherche_d_ecoles_reservees_a_l_admin() throws Exception {
        String admin = tokenWithRole("adm-sch-" + suffix, RoleName.ADMIN);
        String prof = tokenWithRole("prof-sch-" + suffix, RoleName.INSTRUCTOR);
        String code = "e" + suffix;

        mvc.perform(get("/api/v1/admin/schools").header("Authorization", "Bearer " + prof))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/admin/schools").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"name\":\"Lycee\",\"code\":\"A-1\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/admin/schools").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"name\":\"Lycee Test " + suffix
                                + "\",\"code\":\"" + code + "\",\"city\":\"Dakar\",\"country\":\"Senegal\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(code.toUpperCase()))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.currentLicense").doesNotExist());
        mvc.perform(post("/api/v1/admin/schools").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"name\":\"Doublon\",\"code\":\"" + code + "\"}"))
                .andExpect(status().isConflict());

        mvc.perform(get("/api/v1/admin/schools").param("q", "lycee test " + suffix)
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].city").value("Dakar"));
    }

    @Test
    void licences_saisies_renouvelees_suspendues() throws Exception {
        String admin = tokenWithRole("adm-lic-" + suffix, RoleName.ADMIN);
        long schoolId = createSchool(admin, "L" + suffix);
        String base = "/api/v1/admin/schools/" + schoolId + "/licenses";

        // Sans formule ni places : refusée
        mvc.perform(post(base).header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"note\":\"sans rien\"}"))
                .andExpect(status().isBadRequest());

        // Formule Classe : valeurs de la formule, licence en cours
        String body = mvc.perform(post(base).header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"planCode\":\"CLASS\",\"note\":\"virement\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.currentLicense.seats").value(50))
                .andExpect(jsonPath("$.currentLicense.price").value(149.00))
                .andExpect(jsonPath("$.currentLicense.planCode").value("CLASS"))
                .andExpect(jsonPath("$.currentLicense.source").value("MANUAL"))
                .andReturn().getResponse().getContentAsString();
        long firstId = ((Number) JsonPath.read(body, "$.currentLicense.id")).longValue();
        Instant firstEnd = Instant.parse(JsonPath.read(body, "$.currentLicense.endsAt"));
        Instant firstStart = Instant.parse(JsonPath.read(body, "$.currentLicense.startsAt"));
        assertThat(Duration.between(firstStart, firstEnd).toDays()).isEqualTo(365);

        // Renouvellement sur mesure : commence à la fin de la première, sans interruption
        body = mvc.perform(post(base).header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"seats\":80,\"durationDays\":180,\"price\":200}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.licenses.length()").value(2))
                .andExpect(jsonPath("$.currentLicense.id").value(firstId))
                .andReturn().getResponse().getContentAsString();
        List<String> starts = JsonPath.read(body, "$.licenses[?(@.seats == 80)].startsAt");
        assertThat(Instant.parse(starts.get(0))).isEqualTo(firstEnd);

        // Fin avant le début : refusée ; suspension : plus de licence en cours
        mvc.perform(patch("/api/v1/admin/licenses/" + firstId).header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"endsAt\":\"" + firstStart.minusSeconds(60) + "\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/v1/admin/licenses/" + firstId).header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"status\":\"SUSPENDED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentLicense").doesNotExist());
        mvc.perform(patch("/api/v1/admin/licenses/" + firstId).header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"status\":\"ACTIVE\",\"seats\":60}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentLicense.seats").value(60));
    }

    @Test
    void niveaux_scolaires_publics_et_geres_par_l_admin() throws Exception {
        mvc.perform(get("/api/v1/grade-levels"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.code == 'TLE')].name").value("Terminale"))
                .andExpect(jsonPath("$[?(@.code == 'L1')]").isNotEmpty());

        String admin = tokenWithRole("adm-gl-" + suffix, RoleName.ADMIN);
        String prof = tokenWithRole("prof-gl-" + suffix, RoleName.INSTRUCTOR);
        String code = "bts" + suffix;
        mvc.perform(post("/api/v1/admin/grade-levels").header("Authorization", "Bearer " + prof)
                        .contentType(APPLICATION_JSON).content("{\"code\":\"" + code + "\",\"name\":\"BTS\"}"))
                .andExpect(status().isForbidden());
        String body = mvc.perform(post("/api/v1/admin/grade-levels").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"code\":\"" + code + "\",\"name\":\"BTS 1\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(code.toUpperCase()))
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(body, "$.id")).longValue();
        mvc.perform(post("/api/v1/admin/grade-levels").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"code\":\"" + code + "\",\"name\":\"Doublon\"}"))
                .andExpect(status().isConflict());

        mvc.perform(patch("/api/v1/admin/grade-levels/" + id).header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        mvc.perform(get("/api/v1/grade-levels"))
                .andExpect(jsonPath("$[?(@.code == '" + code.toUpperCase() + "')]").isEmpty());
    }

    // --- outils ---

    @Test
    void registre_des_licences_par_situation() throws Exception {
        String admin = tokenWithRole("adm-reg-" + suffix, RoleName.ADMIN);
        long expiring = createSchool(admin, "X" + suffix);
        long lapsed = createSchool(admin, "L" + suffix);
        long renewed = createSchool(admin, "W" + suffix);
        java.time.Instant now = java.time.Instant.now();
        license(admin, expiring, now.minus(java.time.Duration.ofDays(5)), 15);
        license(admin, lapsed, now.minus(java.time.Duration.ofDays(400)), 365);
        license(admin, renewed, now.minus(java.time.Duration.ofDays(400)), 365);
        license(admin, renewed, now.minus(java.time.Duration.ofDays(30)), 365);

        String q = "&q=" + suffix;
        mvc.perform(get("/api/v1/admin/licenses?phase=EXPIRING" + q).header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].schoolCode").value("X" + suffix))
                .andExpect(jsonPath("$.content[0].daysLeft").value(9));
        mvc.perform(get("/api/v1/admin/licenses?phase=LAPSED" + q).header("Authorization", "Bearer " + admin))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].schoolCode").value("L" + suffix));
        mvc.perform(get("/api/v1/admin/licenses?phase=RENEWED" + q).header("Authorization", "Bearer " + admin))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].schoolCode").value("W" + suffix));
        mvc.perform(get("/api/v1/admin/licenses?phase=CURRENT" + q).header("Authorization", "Bearer " + admin))
                .andExpect(jsonPath("$.content", hasSize(1)));
        mvc.perform(get("/api/v1/admin/licenses/summary").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lapsedSchools").isNumber());

        String learner = tokenWithRole("lrn-reg-" + suffix, null);
        mvc.perform(get("/api/v1/admin/licenses").header("Authorization", "Bearer " + learner))
                .andExpect(status().isForbidden());
    }

    private void license(String admin, long schoolId, java.time.Instant start, int days) throws Exception {
        mvc.perform(post("/api/v1/admin/schools/" + schoolId + "/licenses").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON)
                        .content("{\"seats\":30,\"durationDays\":" + days + ",\"startsAt\":\"" + start + "\"}"))
                .andExpect(status().isCreated());
    }

    private long createSchool(String admin, String code) throws Exception {
        String body = mvc.perform(post("/api/v1/admin/schools").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"name\":\"Ecole " + code + "\",\"code\":\"" + code + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    /** Crée un compte {@code <nom>@example.com} (avec le rôle donné en plus d'apprenant) et renvoie son jeton. */
    private String tokenWithRole(String name, RoleName role) throws Exception {
        String email = name + "@example.com";
        mvc.perform(post("/api/v1/auth/register").contentType(APPLICATION_JSON).content(
                        "{\"email\":\"" + email + "\",\"password\":\"password123\",\"fullName\":\"Test " + name + "\"}"))
                .andExpect(status().isCreated());
        if (role != null) {
            User user = userRepository.findByEmailIgnoreCase(email).orElseThrow();
            user.getRoles().add(roleRepository.findByName(role).orElseThrow());
            userRepository.save(user);
        }
        String response = mvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON).content(
                        "{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.accessToken");
    }
}
