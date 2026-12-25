package com.educa.backend.course;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.educa.backend.user.RoleName;
import com.educa.backend.user.RoleRepository;
import com.educa.backend.user.User;
import com.educa.backend.user.UserRepository;
import com.jayway.jsonpath.JsonPath;

/**
 * Ouverture des cours aux écoles : le formateur propose des niveaux, l'admin les confirme (ou corrige) en validant
 * le cours ; une modification ultérieure du formateur repasse en attente de confirmation.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "educa.courses.review-required=true")
class CourseSchoolAccessTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private GradeLevelRepository gradeLevelRepository;

    private String suffix;
    private long seconde;
    private long premiere;
    private long terminale;

    @BeforeEach
    void setUp() {
        suffix = String.valueOf(System.nanoTime());
        seconde = idOf("2NDE");
        premiere = idOf("1RE");
        terminale = idOf("TLE");
    }

    @Test
    void proposition_du_formateur_controlee() throws Exception {
        String prof = tokenWithRole("prof-sa-" + suffix, RoleName.INSTRUCTOR);
        String other = tokenWithRole("autre-sa-" + suffix, RoleName.INSTRUCTOR);
        long id = createCourse(prof);
        String url = "/api/v1/courses/" + id + "/school-access";

        mvc.perform(get(url).header("Authorization", "Bearer " + prof))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.schoolEligible").value(false))
                .andExpect(jsonPath("$.gradeLevels.length()").value(0));
        // Éligible sans niveau, ou cours d'un autre formateur : refusé
        mvc.perform(put(url).header("Authorization", "Bearer " + prof).contentType(APPLICATION_JSON)
                        .content("{\"schoolEligible\":true,\"gradeLevelIds\":[]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put(url).header("Authorization", "Bearer " + prof).contentType(APPLICATION_JSON)
                        .content("{\"schoolEligible\":true,\"gradeLevelIds\":[999999]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put(url).header("Authorization", "Bearer " + other).contentType(APPLICATION_JSON)
                        .content("{\"schoolEligible\":true,\"gradeLevelIds\":[" + terminale + "]}"))
                .andExpect(status().isForbidden());

        mvc.perform(put(url).header("Authorization", "Bearer " + prof).contentType(APPLICATION_JSON)
                        .content("{\"schoolEligible\":true,\"gradeLevelIds\":[" + terminale + "," + premiere + "]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.schoolEligible").value(true))
                .andExpect(jsonPath("$.confirmed").value(false))
                .andExpect(jsonPath("$.gradeLevels[0].code").value("1RE"))
                .andExpect(jsonPath("$.gradeLevels[1].code").value("TLE"));
    }

    @Test
    void validation_du_cours_confirme_les_niveaux_puis_modification_a_reconfirmer() throws Exception {
        String admin = tokenWithRole("adm-sa-" + suffix, RoleName.ADMIN);
        String prof = tokenWithRole("prof-sb-" + suffix, RoleName.INSTRUCTOR);
        long id = createCourse(prof);
        String url = "/api/v1/courses/" + id + "/school-access";
        mvc.perform(put(url).header("Authorization", "Bearer " + prof).contentType(APPLICATION_JSON)
                .content("{\"schoolEligible\":true,\"gradeLevelIds\":[" + terminale + "]}"));
        mvc.perform(post("/api/v1/courses/" + id + "/chapters").header("Authorization", "Bearer " + prof)
                .contentType(APPLICATION_JSON).content("{\"title\":\"Chapitre 1\",\"position\":1}"));
        mvc.perform(post("/api/v1/courses/" + id + "/submit-review").header("Authorization", "Bearer " + prof))
                .andExpect(status().isOk());

        // L'admin corrige les niveaux en validant : Seconde + Première au lieu de Terminale
        mvc.perform(get(url).header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gradeLevels[0].code").value("TLE"));
        mvc.perform(post("/api/v1/admin/course-reviews/" + id + "/approve").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"gradeLevelIds\":[" + seconde + "," + premiere + "]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.published").value(true));
        mvc.perform(get(url).header("Authorization", "Bearer " + prof))
                .andExpect(jsonPath("$.confirmed").value(true))
                .andExpect(jsonPath("$.gradeLevels.length()").value(2))
                .andExpect(jsonPath("$.gradeLevels[0].code").value("2NDE"));

        // Réenregistrer sans changement garde la confirmation
        mvc.perform(put(url).header("Authorization", "Bearer " + prof).contentType(APPLICATION_JSON)
                        .content("{\"schoolEligible\":true,\"gradeLevelIds\":[" + premiere + "," + seconde + "]}"))
                .andExpect(jsonPath("$.confirmed").value(true));

        // Le formateur ajoute Terminale : à reconfirmer, visible dans la file de l'admin
        mvc.perform(put(url).header("Authorization", "Bearer " + prof).contentType(APPLICATION_JSON)
                        .content("{\"schoolEligible\":true,\"gradeLevelIds\":[" + seconde + "," + premiere + ","
                                + terminale + "]}"))
                .andExpect(jsonPath("$.confirmed").value(false));
        String queue = mvc.perform(get("/api/v1/admin/school-access-reviews").param("size", "100")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<Object>>read(queue, "$.content[?(@.courseId == " + id + ")]")).hasSize(1);
        mvc.perform(get("/api/v1/admin/course-reviews/count").header("Authorization", "Bearer " + admin))
                .andExpect(jsonPath("$.schoolAccess").isNumber());
        mvc.perform(post("/api/v1/admin/courses/" + id + "/school-access/confirm").header("Authorization", "Bearer " + prof))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/admin/courses/" + id + "/school-access/confirm").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.confirmed").value(true))
                .andExpect(jsonPath("$.gradeLevels.length()").value(3));
    }

    @Test
    void confirmation_refusee_pour_un_cours_non_ouvert_aux_ecoles() throws Exception {
        String admin = tokenWithRole("adm-sc-" + suffix, RoleName.ADMIN);
        String prof = tokenWithRole("prof-sc-" + suffix, RoleName.INSTRUCTOR);
        long id = createCourse(prof);
        mvc.perform(post("/api/v1/admin/courses/" + id + "/school-access/confirm").header("Authorization", "Bearer " + admin))
                .andExpect(status().isConflict());
        // Un admin qui fixe l'ouverture la confirme directement
        mvc.perform(put("/api/v1/courses/" + id + "/school-access").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"schoolEligible\":true,\"gradeLevelIds\":[" + terminale + "]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.confirmed").value(true));
    }

    // --- outils ---

    private long idOf(String code) {
        return gradeLevelRepository.findAll().stream().filter(level -> level.getCode().equals(code))
                .findFirst().orElseThrow().getId();
    }

    private long createCourse(String token) throws Exception {
        String body = mvc.perform(post("/api/v1/courses").header("Authorization", "Bearer " + token)
                        .contentType(APPLICATION_JSON)
                        .content("{\"title\":\"Cours ecole " + suffix + "\",\"language\":\"fr\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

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
