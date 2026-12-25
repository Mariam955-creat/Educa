package com.educa.backend.school;

import static org.hamcrest.Matchers.contains;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.educa.backend.user.RoleName;
import com.educa.backend.user.RoleRepository;
import com.educa.backend.user.User;
import com.educa.backend.user.UserRepository;
import com.jayway.jsonpath.JsonPath;

/** Module école, étape 4 : accès des élèves aux cours de leur niveau grâce à la licence, restrictions du compte. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SchoolAccessTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    private String suffix;
    private String admin;
    private String manager;
    private long schoolId;
    private long licenseId;
    private long courseSixth;
    private long courseTerminale;
    private long coursePrivate;

    @BeforeEach
    void setUp() throws Exception {
        String nano = String.valueOf(System.nanoTime());
        suffix = nano.substring(nano.length() - 7);
        admin = account("adm-acc-" + suffix, RoleName.ADMIN)[0];
        String prof = account("prof-acc-" + suffix, RoleName.INSTRUCTOR)[0];
        courseSixth = publishedCourse(prof, "Maths 6e", "29.99");
        courseTerminale = publishedCourse(prof, "Philo terminale", "19.99");
        coursePrivate = publishedCourse(prof, "Cours payant hors licence", "24.99");
        openToSchools(courseSixth, "6E");
        openToSchools(courseTerminale, "TLE");

        String school = mvc.perform(post("/api/v1/admin/schools").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"name\":\"Lycée A" + suffix + "\",\"code\":\"A" + suffix + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        schoolId = ((Number) JsonPath.read(school, "$.id")).longValue();
        String[] tokens = account("mgr-acc-" + suffix, null);
        mvc.perform(put("/api/v1/admin/schools/" + schoolId + "/manager").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"email\":\"mgr-acc-" + suffix + "@example.com\"}"))
                .andExpect(status().isOk());
        String detail = mvc.perform(post("/api/v1/admin/schools/" + schoolId + "/licenses")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"seats\":10,\"durationDays\":365}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        licenseId = ((Number) JsonPath.read(detail, "$.licenses[0].id")).longValue();
        manager = refresh(tokens[1]);
    }

    @Test
    void un_eleve_suit_gratuitement_les_cours_de_son_niveau_et_rien_d_autre() throws Exception {
        String student = student("Awa", "6E");

        mvc.perform(get("/api/v1/me/school-courses").header("Authorization", "Bearer " + student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gradeLevel.code").value("6E"))
                .andExpect(jsonPath("$.licenseActive").value(true))
                .andExpect(jsonPath("$.courses[*].id").value(contains((int) courseSixth)));

        enroll(student, courseSixth).andExpect(status().isCreated());
        enroll(student, courseSixth).andExpect(status().isConflict());
        enroll(student, courseTerminale).andExpect(status().isForbidden());
        enroll(student, coursePrivate).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/courses/" + courseSixth + "/progress").header("Authorization", "Bearer " + student))
                .andExpect(status().isOk());

        // Un compte élève n'achète pas, ne publie pas d'avis, garde un profil privé, n'inscrit pas d'école
        mvc.perform(post("/api/v1/courses/" + coursePrivate + "/checkout").header("Authorization", "Bearer " + student)
                        .contentType(APPLICATION_JSON).content("{\"provider\":\"STRIPE\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/cart/checkout").header("Authorization", "Bearer " + student)
                        .contentType(APPLICATION_JSON).content("{\"courseIds\":[" + coursePrivate + "],\"provider\":\"STRIPE\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/subscription/checkout").header("Authorization", "Bearer " + student)
                        .contentType(APPLICATION_JSON).content("{\"provider\":\"STRIPE\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/v1/courses/" + courseSixth + "/rating").header("Authorization", "Bearer " + student)
                        .contentType(APPLICATION_JSON).content("{\"stars\":5}"))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/auth/me").header("Authorization", "Bearer " + student)
                        .contentType(APPLICATION_JSON).content("{\"profilePublic\":true}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/me/school").header("Authorization", "Bearer " + student)
                        .contentType(APPLICATION_JSON).content("{\"name\":\"Pirate\",\"code\":\"P" + suffix + "\"}"))
                .andExpect(status().isForbidden());

        // Un apprenant ordinaire n'a pas de cours d'école
        String learner = account("lea-acc-" + suffix, null)[0];
        mvc.perform(get("/api/v1/me/school-courses").header("Authorization", "Bearer " + learner))
                .andExpect(status().isNotFound());
    }

    @Test
    void le_contenu_se_verrouille_quand_la_licence_ou_l_ecole_est_suspendue() throws Exception {
        String student = student("Moussa", "TLE");
        enroll(student, courseTerminale).andExpect(status().isCreated());

        mvc.perform(patch("/api/v1/admin/licenses/" + licenseId).header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"status\":\"SUSPENDED\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/courses/" + courseTerminale + "/progress").header("Authorization", "Bearer " + student))
                .andExpect(status().isPaymentRequired());
        mvc.perform(get("/api/v1/me/school-courses").header("Authorization", "Bearer " + student))
                .andExpect(jsonPath("$.licenseActive").value(false));

        mvc.perform(patch("/api/v1/admin/licenses/" + licenseId).header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/courses/" + courseTerminale + "/progress").header("Authorization", "Bearer " + student))
                .andExpect(status().isOk());

        mvc.perform(patch("/api/v1/admin/schools/" + schoolId).header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"status\":\"SUSPENDED\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/courses/" + courseTerminale + "/progress").header("Authorization", "Bearer " + student))
                .andExpect(status().isPaymentRequired());
    }

    @Test
    void avec_un_mot_de_passe_provisoire_l_api_n_autorise_que_son_changement() throws Exception {
        String[] created = createStudent("Fatou", "6E");
        String login = mvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON)
                        .content("{\"email\":\"" + created[0] + "\",\"password\":\"" + created[1] + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String temporary = JsonPath.read(login, "$.accessToken");

        mvc.perform(get("/api/v1/me/school-courses").header("Authorization", "Bearer " + temporary))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + temporary))
                .andExpect(status().isOk());
        String changed = mvc.perform(post("/api/v1/auth/me/password").header("Authorization", "Bearer " + temporary)
                        .contentType(APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + created[1] + "\",\"newPassword\":\"nouveau123\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        mvc.perform(get("/api/v1/me/school-courses")
                        .header("Authorization", "Bearer " + JsonPath.read(changed, "$.accessToken")))
                .andExpect(status().isOk());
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
