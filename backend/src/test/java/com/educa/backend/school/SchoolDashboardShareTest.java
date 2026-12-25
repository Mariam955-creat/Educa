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

/** Module école, étape 5 : tableau de bord de l'école, suivi des élèves, part des formateurs sur les licences. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SchoolDashboardShareTest {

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
        admin = account("adm-dash-" + suffix, RoleName.ADMIN)[0];
    }

    @Test
    void la_moitie_de_la_licence_est_partagee_au_prorata_des_inscriptions_et_l_ecole_suit_ses_eleves() throws Exception {
        String profA = account("prof-a-" + suffix, RoleName.INSTRUCTOR)[0];
        String profB = account("prof-b-" + suffix, RoleName.INSTRUCTOR)[0];
        long courseA = publishedCourse(profA, "Maths", "29.99");
        long courseB = publishedCourse(profB, "Français", "19.99");
        openToSchools(courseA, "6E");
        openToSchools(courseB, "6E");
        school("D" + suffix, 100);

        String s1 = student("Awa", "6E");
        String s2 = student("Moussa", "6E");
        enroll(s1, courseA).andExpect(status().isCreated());
        enroll(s1, courseB).andExpect(status().isCreated());
        enroll(s2, courseA).andExpect(status().isCreated());

        // 100 € × 50 % = 50 € pour 3 inscriptions : 16,66 € chacune (arrondi inférieur)
        mvc.perform(get("/api/v1/instructor/sales").header("Authorization", "Bearer " + profA))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].kind").value("SCHOOL_LICENSE"))
                .andExpect(jsonPath("$[0].buyerName").value("Collège D" + suffix))
                .andExpect(jsonPath("$[0].amount").value(33.32));
        mvc.perform(get("/api/v1/instructor/sales").header("Authorization", "Bearer " + profB))
                .andExpect(jsonPath("$[0].amount").value(16.66));

        mvc.perform(get("/api/v1/me/school/dashboard").header("Authorization", "Bearer " + manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.students").value(2))
                .andExpect(jsonPath("$.signedIn").value(2))
                .andExpect(jsonPath("$.enrollments").value(3))
                .andExpect(jsonPath("$.levels[0].level.code").value("6E"))
                .andExpect(jsonPath("$.levels[0].students").value(2))
                .andExpect(jsonPath("$.courses[0].courseId").value((int) courseA))
                .andExpect(jsonPath("$.courses[0].enrollments").value(2));

        String list = mvc.perform(get("/api/v1/me/school/students").header("Authorization", "Bearer " + manager))
                .andExpect(jsonPath("$.content[?(@.fullName == 'Awa')].courses").value(contains(2)))
                .andReturn().getResponse().getContentAsString();
        List<Number> ids = JsonPath.read(list, "$.content[?(@.fullName == 'Awa')].id");
        mvc.perform(get("/api/v1/me/school/students/" + ids.get(0) + "/courses").header("Authorization", "Bearer " + manager))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].progressPercent").value(0));
    }

    @Test
    void une_licence_gratuite_ne_rapporte_rien_aux_formateurs() throws Exception {
        String prof = account("prof-f-" + suffix, RoleName.INSTRUCTOR)[0];
        long course = publishedCourse(prof, "Sciences", "9.99");
        openToSchools(course, "5E");
        school("F" + suffix, 0);
        enroll(student("Fatou", "5E"), course).andExpect(status().isCreated());
        mvc.perform(get("/api/v1/instructor/sales").header("Authorization", "Bearer " + prof))
                .andExpect(jsonPath("$.length()").value(0));
    }

    /** École avec gestionnaire et licence de 10 places au prix donné. */
    private void school(String code, int price) throws Exception {
        String school = mvc.perform(post("/api/v1/admin/schools").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"name\":\"Collège " + code + "\",\"code\":\"" + code + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(school, "$.id")).longValue();
        String[] tokens = account("mgr-" + code.toLowerCase(), null);
        mvc.perform(put("/api/v1/admin/schools/" + id + "/manager").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"email\":\"mgr-" + code.toLowerCase() + "@example.com\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/admin/schools/" + id + "/licenses").header("Authorization", "Bearer " + admin)
                        .contentType(APPLICATION_JSON).content("{\"seats\":10,\"durationDays\":365,\"price\":" + price + "}"))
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
