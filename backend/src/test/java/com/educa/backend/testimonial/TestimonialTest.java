package com.educa.backend.testimonial;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.educa.backend.user.RoleName;
import com.educa.backend.user.RoleRepository;
import com.educa.backend.user.User;
import com.educa.backend.user.UserRepository;
import com.jayway.jsonpath.JsonPath;

/** Module « Témoignages », étape T.1 : éligibilité, dépôt, modération, mise en avant, affichage public. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class TestimonialTest {

    private static final String TEXT = "Grâce à Omnia j'ai appris Python à mon rythme et obtenu mon certificat.";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    private String suffix;
    private String admin;
    private String manager;

    @BeforeEach
    void setUp() throws Exception {
        String nano = String.valueOf(System.nanoTime());
        suffix = nano.substring(nano.length() - 7);
        admin = account("adm-tst-" + suffix, RoleName.ADMIN)[0];
    }

    @Test
    void seul_un_compte_qui_a_utilise_omnia_peut_temoigner() throws Exception {
        String prof = account("prof-tst-" + suffix, RoleName.INSTRUCTOR)[0];
        String learner = account("learn-tst-" + suffix, null)[0];

        mvc.perform(get("/api/v1/me/testimonial").header("Authorization", "Bearer " + prof))
                .andExpect(jsonPath("$.allowedAudiences", empty()));
        save(learner, "LEARNER", TEXT, 5, true).andExpect(status().isForbidden());

        long course = publishedCourse(prof, "Cours libre", "0");
        mvc.perform(get("/api/v1/me/testimonial").header("Authorization", "Bearer " + prof))
                .andExpect(jsonPath("$.allowedAudiences[0]").value("INSTRUCTOR"));

        enroll(learner, course).andExpect(status().isCreated());
        followAll(prof, learner, course);
        mvc.perform(get("/api/v1/me/testimonial").header("Authorization", "Bearer " + learner))
                .andExpect(jsonPath("$.allowedAudiences[0]").value("LEARNER"))
                .andExpect(jsonPath("$.testimonial").doesNotExist());
        save(learner, "INSTRUCTOR", TEXT, 5, true).andExpect(status().isForbidden());

        save(learner, "LEARNER", "Trop court", 5, true).andExpect(status().isBadRequest());
        save(learner, "LEARNER", TEXT, 5, false).andExpect(status().isBadRequest());
        save(learner, "LEARNER", TEXT, 0, true).andExpect(status().isBadRequest());
        save(learner, "LEARNER", TEXT, 5, true).andExpect(status().isOk())
                .andExpect(jsonPath("$.testimonial.status").value("PENDING"));
        save(learner, "LEARNER", TEXT + " Merci !", 4, true).andExpect(status().isOk());
        mvc.perform(get("/api/v1/admin/testimonials?status=PENDING").header("Authorization", "Bearer " + admin))
                .andExpect(jsonPath("$.content[?(@.author.fullName == 'Test learn-tst-" + suffix + "')].stars")
                        .value(contains(4)));
        mvc.perform(get("/api/v1/testimonials"))
                .andExpect(jsonPath("$.content[*].author.fullName", not(hasItem("Test learn-tst-" + suffix))));
    }

    @Test
    void l_admin_publie_met_en_avant_refuse_et_l_auteur_est_prevenu() throws Exception {
        String prof = account("prof-mod-" + suffix, RoleName.INSTRUCTOR)[0];
        publishedCourse(prof, "Cours modéré", "0");
        String body = save(prof, "INSTRUCTOR", TEXT, 5, true).andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(body, "$.testimonial.id")).longValue();
        String name = "Test prof-mod-" + suffix;

        mvc.perform(patch("/api/v1/admin/testimonials/" + id).header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"featured\":true}"))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/v1/admin/testimonials/" + id + "/approve").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("APPROVED"));
        mvc.perform(patch("/api/v1/admin/testimonials/" + id).header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"featured\":true,\"position\":1}"))
                .andExpect(jsonPath("$.featured").value(true));
        mvc.perform(get("/api/v1/testimonials?featured=true"))
                .andExpect(jsonPath("$.content[*].author.fullName", hasItem(name)))
                .andExpect(jsonPath("$.content[?(@.id == " + id + ")].audience").value(contains("INSTRUCTOR")));
        mvc.perform(get("/api/v1/testimonials?audience=LEARNER"))
                .andExpect(jsonPath("$.content[*].author.fullName", not(hasItem(name))));
        mvc.perform(get("/api/v1/testimonials/summary")).andExpect(jsonPath("$.count").isNumber());
        mvc.perform(get("/api/v1/me/notifications").header("Authorization", "Bearer " + prof))
                .andExpect(jsonPath("$.items[*].type", hasItem("TESTIMONIAL_APPROVED")));

        // une modification repasse en attente et disparaît du public
        save(prof, "INSTRUCTOR", TEXT + " Encore mieux.", 5, true)
                .andExpect(jsonPath("$.testimonial.status").value("PENDING"));
        mvc.perform(get("/api/v1/testimonials"))
                .andExpect(jsonPath("$.content[*].author.fullName", not(hasItem(name))));

        mvc.perform(post("/api/v1/admin/testimonials/" + id + "/reject").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"reason\":\" \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/admin/testimonials/" + id + "/reject").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"reason\":\"Texte hors sujet\"}"))
                .andExpect(jsonPath("$.status").value("REJECTED")).andExpect(jsonPath("$.featured").value(false));
        mvc.perform(get("/api/v1/me/testimonial").header("Authorization", "Bearer " + prof))
                .andExpect(jsonPath("$.testimonial.rejectionReason").value("Texte hors sujet"));
        mvc.perform(get("/api/v1/me/notifications").header("Authorization", "Bearer " + prof))
                .andExpect(jsonPath("$.items[*].type", hasItem("TESTIMONIAL_REJECTED")));

        mvc.perform(get("/api/v1/admin/testimonials").header("Authorization", "Bearer " + prof))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/me/testimonial").header("Authorization", "Bearer " + prof))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/me/testimonial").header("Authorization", "Bearer " + prof))
                .andExpect(jsonPath("$.testimonial").doesNotExist());
    }

    @Test
    void ecole_eleve_refuse_et_compte_desactive_masque() throws Exception {
        school("T" + suffix);
        mvc.perform(get("/api/v1/me/testimonial").header("Authorization", "Bearer " + manager))
                .andExpect(jsonPath("$.allowedAudiences[0]").value("SCHOOL"));
        String body = save(manager, "SCHOOL", TEXT, 5, true).andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(body, "$.testimonial.id")).longValue();
        mvc.perform(post("/api/v1/admin/testimonials/" + id + "/approve").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/testimonials?audience=SCHOOL"))
                .andExpect(jsonPath("$.content[?(@.id == " + id + ")].author.schoolName")
                        .value(contains("Collège T" + suffix)));

        String eleve = student("Awa", "6E");
        save(eleve, "LEARNER", TEXT, 5, true).andExpect(status().isForbidden());

        // le compte du gestionnaire est désactivé : son témoignage n'est plus affiché
        long managerId = userRepository.findByEmailIgnoreCase("mgr-t" + suffix + "@example.com").orElseThrow().getId();
        mvc.perform(patch("/api/v1/admin/users/" + managerId + "/status").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"enabled\":false}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/testimonials?audience=SCHOOL"))
                .andExpect(jsonPath("$.content[?(@.id == " + id + ")]", empty()));
    }

    private org.springframework.test.web.servlet.ResultActions save(String token, String audience, String text,
            int stars, boolean consent) throws Exception {
        return mvc.perform(put("/api/v1/me/testimonial").header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content("{\"audience\":\"" + audience + "\",\"body\":\"" + text + "\",\"stars\":" + stars
                        + ",\"language\":\"fr\",\"consent\":" + consent + "}"));
    }

    /** Ajoute un chapitre et un contenu au cours, puis le fait terminer par l'apprenant (100 %). */
    private void followAll(String prof, String learner, long courseId) throws Exception {
        String chapter = mvc.perform(post("/api/v1/courses/" + courseId + "/chapters").header("Authorization", "Bearer " + prof)
                        .contentType(APPLICATION_JSON).content("{\"title\":\"Chapitre\",\"position\":1}"))
                .andReturn().getResponse().getContentAsString();
        long chapterId = ((Number) JsonPath.read(chapter, "$.id")).longValue();
        String content = mvc.perform(post("/api/v1/chapters/" + chapterId + "/contents").header("Authorization", "Bearer " + prof)
                        .contentType(APPLICATION_JSON)
                        .content("{\"type\":\"TEXT\",\"title\":\"Lecon\",\"position\":1,\"textBody\":\"x\"}"))
                .andReturn().getResponse().getContentAsString();
        long contentId = ((Number) JsonPath.read(content, "$.id")).longValue();
        mvc.perform(post("/api/v1/contents/" + contentId + "/complete").header("Authorization", "Bearer " + learner))
                .andExpect(status().isOk());
    }

    /** École avec gestionnaire et licence de 10 places. */
    private void school(String code) throws Exception {
        String school = mvc.perform(post("/api/v1/admin/schools").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"name\":\"Collège " + code + "\",\"code\":\"" + code + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(school, "$.id")).longValue();
        String[] tokens = account("mgr-" + code.toLowerCase(), null);
        mvc.perform(put("/api/v1/admin/schools/" + id + "/manager").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"email\":\"mgr-" + code.toLowerCase() + "@example.com\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/admin/schools/" + id + "/licenses").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"seats\":10,\"durationDays\":365,\"price\":0}"))
                .andExpect(status().isCreated());
        manager = refresh(tokens[1]);
    }

    // ---------- outils ----------

    private org.springframework.test.web.servlet.ResultActions enroll(String token, long courseId) throws Exception {
        return mvc.perform(post("/api/v1/courses/" + courseId + "/enroll").header("Authorization", "Bearer " + token));
    }

    /** Élève créé par le gestionnaire : identifiant et mot de passe provisoire. */
    private String[] createStudent(String name, String level) throws Exception {
        String body = mvc.perform(post("/api/v1/me/school/students").header("Authorization", "Bearer " + manager)
                        .contentType(APPLICATION_JSON)
                        .content("{\"fullName\":\"" + name + "\",\"gradeLevelId\":" + levelId(level) + "}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return new String[] {JsonPath.read(body, "$.student.username"), JsonPath.read(body, "$.password")};
    }

    /** Élève connecté, mot de passe provisoire déjà changé. */
    private String student(String name, String level) throws Exception {
        String[] created = createStudent(name, level);
        String login = mvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON)
                        .content("{\"email\":\"" + created[0] + "\",\"password\":\"" + created[1] + "\"}"))
                .andReturn().getResponse().getContentAsString();
        String changed = mvc.perform(post("/api/v1/auth/me/password")
                        .header("Authorization", "Bearer " + JsonPath.read(login, "$.accessToken"))
                        .contentType(APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + created[1] + "\",\"newPassword\":\"eleve1234\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(changed, "$.accessToken");
    }

    private long publishedCourse(String prof, String title, String price) throws Exception {
        String body = mvc.perform(post("/api/v1/courses").header("Authorization", "Bearer " + prof)
                        .contentType(APPLICATION_JSON)
                        .content("{\"title\":\"" + title + " " + suffix + "\",\"language\":\"fr\",\"price\":" + price + "}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(body, "$.id")).longValue();
        mvc.perform(post("/api/v1/courses/" + id + "/publish").header("Authorization", "Bearer " + prof))
                .andExpect(status().isOk());
        return id;
    }

    /** L'admin ouvre directement le cours aux écoles pour ce niveau (confirmé d'office). */
    private void openToSchools(long courseId, String level) throws Exception {
        mvc.perform(put("/api/v1/courses/" + courseId + "/school-access").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON)
                        .content("{\"schoolEligible\":true,\"gradeLevelIds\":[" + levelId(level) + "]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.confirmed").value(true));
    }

    private long levelId(String code) throws Exception {
        String body = mvc.perform(get("/api/v1/grade-levels")).andReturn().getResponse().getContentAsString();
        List<Number> ids = JsonPath.read(body, "$[?(@.code == '" + code + "')].id");
        return ids.get(0).longValue();
    }

    private String refresh(String refreshToken) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/refresh").contentType(APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.accessToken");
    }

    private String[] account(String name, RoleName role) throws Exception {
        String email = name + "@example.com";
        mvc.perform(post("/api/v1/auth/register").contentType(APPLICATION_JSON).content(
                        "{\"email\":\"" + email + "\",\"password\":\"password123\",\"fullName\":\"Test " + name + "\"}"))
                .andExpect(status().isCreated());
        if (role != null) {
            User user = userRepository.findByEmailIgnoreCase(email).orElseThrow();
            user.getRoles().add(roleRepository.findByName(role).orElseThrow());
            userRepository.save(user);
        }
        String body = mvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andReturn().getResponse().getContentAsString();
        return new String[] {JsonPath.read(body, "$.accessToken"), JsonPath.read(body, "$.refreshToken")};
    }
}
