package com.spotroute.service;

import com.spotroute.core.exceptions.CustomException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Slf4j
@Service
public class TwilioVerifyService {

    private final RestClient restClient;
    private final String accountSid;
    private final String authToken;
    private final String verifyServiceSid;

    public TwilioVerifyService(
            RestClient.Builder restClientBuilder,
            @Value("${twilio.account-sid}") String accountSid,
            @Value("${twilio.auth-token}") String authToken,
            @Value("${twilio.verify-service-sid}") String verifyServiceSid) {
        this.restClient = restClientBuilder.baseUrl("https://verify.twilio.com/v2").build();
        this.accountSid = accountSid;
        this.authToken = authToken;
        this.verifyServiceSid = verifyServiceSid;
    }

    public void requestVerification(String phoneNumber) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("To", phoneNumber);
        form.add("Channel", "sms");

        execute("/Services/{verifyServiceSid}/Verifications", form);
    }

    public boolean verifyCode(String phoneNumber, String code) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("To", phoneNumber);
        form.add("Code", code);

        VerificationCheck response = execute(
                "/Services/{verifyServiceSid}/VerificationCheck",
                form);
        return response != null && "approved".equalsIgnoreCase(response.status());
    }

    private VerificationCheck execute(String path, MultiValueMap<String, String> form) {
        if (accountSid == null || accountSid.isBlank()
                || authToken == null || authToken.isBlank()
                || verifyServiceSid == null || verifyServiceSid.isBlank()) {
            throw new CustomException("Phone verification is not configured", HttpStatus.SERVICE_UNAVAILABLE);
        }

        try {
            return restClient.post()
                    .uri(path, verifyServiceSid.trim())
                    .headers(headers -> headers.setBasicAuth(accountSid.trim(), authToken.trim()))
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(VerificationCheck.class);
        } catch (RestClientResponseException ex) {
            int status = ex.getStatusCode().value();
            String responseBody = ex.getResponseBodyAsString();
            log.warn("Twilio Verify request failed. status={}, body={}", status, responseBody);
            if ("/Services/{verifyServiceSid}/VerificationCheck".equals(path)
                    && (status == 400 || status == 404)) {
                return new VerificationCheck("pending");
            }
            if (status == 400 && "/Services/{verifyServiceSid}/Verifications".equals(path)) {
                throw new CustomException("Could not send a verification code to that phone number", HttpStatus.BAD_REQUEST);
            }
            if (status == 429) {
                throw new CustomException("Too many verification attempts", HttpStatus.TOO_MANY_REQUESTS);
            }
            log.warn("Twilio Verify request failed with status {}", status);
            throw new CustomException("Phone verification provider is unavailable", HttpStatus.BAD_GATEWAY);
        } catch (RestClientException ex) {
            log.warn("Twilio Verify request failed: {}", ex.getMessage());
            throw new CustomException("Phone verification provider is unavailable", HttpStatus.BAD_GATEWAY);
        }
    }

    private record VerificationCheck(String status) {
    }
}
