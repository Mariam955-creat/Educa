package com.educa.backend.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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

/** Profil public : masqué par défaut, visible sur choix, toujours visible pour un formateur. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class MemberProfileTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Test
    void un_apprenant_choisit_de_montrer_son_profil() throws Exception {
        String owner = registerAndLogin("profil-a@example.com");
        String other = registerAndLogin("profil-b@example.com");
        Long id = idOf("profil-a@example.com");

        profile(id, owner).andExpect(status().isOk()).andExpect(jsonPath("$.visible").value(false));
        profile(id, other).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/users/" + id + "/profile")).andExpect(status().isUnauthorized());

        mvc.perform(patch("/api/v1/auth/me").header("Authorization", "Bearer " + owner)
                        .contentType(APPLICATION_JSON).content("{\"profilePublic\":true,\"phone\":\"0601020304\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.profilePublic").value(true));

        String body = profile(id, other).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("0601020304").doesNotContain("profil-a@example.com");
    }

    @Test
    void le_profil_d_un_formateur_est_toujours_visible_et_disparait_si_le_compte_est_ferme() throws Exception {
        registerAndLogin("profil-c@example.com");
        String other = registerAndLogin("profil-d@example.com");
        User teacher = userRepository.findByEmailIgnoreCase("profil-c@example.com").orElseThrow();
        teacher.getRoles().add(roleRepository.findByName(RoleName.INSTRUCTOR).orElseThrow());
        userRepository.saveAndFlush(teacher);

        profile(teacher.getId(), other).andExpect(status().isOk()).andExpect(jsonPath("$.instructor").value(true));
        mvc.perform(get("/api/v1/courses").param("instructorId", teacher.getId().toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty());

        teacher.setDeletedAt(java.time.Instant.now());
        userRepository.saveAndFlush(teacher);
        profile(teacher.getId(), other).andExpect(status().isNotFound());
    }

    private ResultActions profile(Long id, String token) throws Exception {
        return mvc.perform(get("/api/v1/users/" + id + "/profile").header("Authorization", "Bearer " + token));
    }

    private Long idOf(String email) {
        return userRepository.findByEmailIgnoreCase(email).orElseThrow().getId();
    }

    private String registerAndLogin(String email) throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\",\"fullName\":\"Test\"}"))
                .andExpect(status().isCreated());
        return JsonPath.read(mvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andReturn().getResponse().getContentAsString(), "$.accessToken");
    }
}
