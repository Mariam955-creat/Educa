package com.educa.backend.user;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

/** Photo de profil : envoi, lecture sans jeton, remplacement, retrait, formats refusés. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class UserPhotoTest {

    private static final byte[] PNG = { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13 };

    @Autowired
    private MockMvc mvc;

    @Test
    void envoyer_remplacer_puis_retirer_sa_photo() throws Exception {
        String token = registerAndLogin("photo@example.com");

        String first = photoUrl(upload(token, PNG).andExpect(status().isOk())
                .andExpect(jsonPath("$.photoUrl").value(startsWith("/api/v1/avatars/"))));
        mvc.perform(get(first)).andExpect(status().isOk()).andExpect(header().string("Content-Type", "image/png"));

        String second = photoUrl(upload(token, PNG).andExpect(status().isOk()));
        mvc.perform(get(first)).andExpect(status().isNotFound());
        mvc.perform(get(second)).andExpect(status().isOk());

        mvc.perform(delete("/api/v1/auth/me/photo").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photoUrl").doesNotExist());
        mvc.perform(get(second)).andExpect(status().isNotFound());
    }

    @Test
    void un_fichier_qui_n_est_pas_une_image_est_refuse() throws Exception {
        String token = registerAndLogin("photo-svg@example.com");
        upload(token, "<svg xmlns='http://www.w3.org/2000/svg'/>".getBytes())
                .andExpect(status().isUnsupportedMediaType());
        mvc.perform(multipart("/api/v1/auth/me/photo").file(new MockMultipartFile("file", PNG)))
                .andExpect(status().isUnauthorized());
    }

    private ResultActions upload(String token, byte[] content) throws Exception {
        return mvc.perform(multipart("/api/v1/auth/me/photo")
                .file(new MockMultipartFile("file", "photo.png", "image/png", content))
                .header("Authorization", "Bearer " + token));
    }

    private static String photoUrl(ResultActions result) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.photoUrl");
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
