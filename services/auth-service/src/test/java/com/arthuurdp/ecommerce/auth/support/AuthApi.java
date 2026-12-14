package com.arthuurdp.ecommerce.auth.support;

import com.jayway.jsonpath.JsonPath;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public class AuthApi {
    private final MockMvc mvc;

    public AuthApi(MockMvc mvc) {
        this.mvc = mvc;
    }

    public record Tokens(String accessToken, String refreshToken) {
    }

    public ResultActions register(String email, String password) throws Exception {
        return postJson("/v1/auth/register", """
                {"email": "%s", "password": "%s"}
                """.formatted(email, password));
    }

    public ResultActions login(String email, String password) throws Exception {
        return postJson("/v1/auth/login", """
                {"email": "%s", "password": "%s"}
                """.formatted(email, password));
    }

    public ResultActions refresh(String refreshToken) throws Exception {
        return postJson("/v1/auth/refresh", """
                {"refreshToken": "%s"}
                """.formatted(refreshToken));
    }

    public ResultActions refresh(String refreshToken, String authorizationHeader) throws Exception {
        return mvc.perform(post("/v1/auth/refresh").header(HttpHeaders.AUTHORIZATION, authorizationHeader).contentType(MediaType.APPLICATION_JSON).content("""
                {"refreshToken": "%s"}
                """.formatted(refreshToken)));
    }

    public ResultActions logout(String refreshToken) throws Exception {
        return postJson("/v1/auth/logout", """
                {"refreshToken": "%s"}
                """.formatted(refreshToken));
    }

    public ResultActions me(String authorizationHeader) throws Exception {
        return authorizationHeader == null ? mvc.perform(get("/v1/auth/me")) : mvc.perform(get("/v1/auth/me").header(HttpHeaders.AUTHORIZATION, authorizationHeader));
    }

    public Tokens registerAndLogin(String email, String password) throws Exception {
        register(email, password).andExpect(status().isCreated());
        return tokensFrom(login(email, password).andExpect(status().isOk()));
    }

    public static Tokens tokensFrom(ResultActions result) throws Exception {
        String body = result.andReturn().getResponse().getContentAsString();
        return new Tokens(JsonPath.read(body, "$.accessToken"), JsonPath.read(body, "$.refreshToken"));
    }

    private ResultActions postJson(String path, String json) throws Exception {
        return mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(json));
    }
}
