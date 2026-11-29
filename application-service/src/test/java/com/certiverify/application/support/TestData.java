package com.certiverify.application.support;

import java.nio.charset.StandardCharsets;
import java.util.Collections;

import com.certiverify.application.dto.ApplicationRequest;
import com.certiverify.application.dto.CertificateResponse;

import feign.FeignException;
import feign.Request;
import feign.Response;

/** Small builders shared by the tests. */
public final class TestData {

    private TestData() {
    }

    public static ApplicationRequest request(String applicant, String institution, String course) {

        ApplicationRequest request = new ApplicationRequest();
        request.setApplicantName(applicant);
        request.setInstitutionName(institution);
        request.setCourseName(course);
        return request;
    }

    public static CertificateResponse certificate(String id, String status) {

        CertificateResponse response = new CertificateResponse();
        response.setCertificateId(id);
        response.setStatus(status);
        return response;
    }

    /** A FeignException with the given HTTP status, as Feign itself would create it. */
    public static FeignException feign(int status) {

        Request request = Request.create(
                Request.HttpMethod.POST,
                "http://CERTIFICATE-SERVICE/api/certificates",
                Collections.emptyMap(),
                null,
                StandardCharsets.UTF_8,
                null);

        Response response = Response.builder()
                .status(status)
                .reason("test")
                .request(request)
                .headers(Collections.emptyMap())
                .build();

        return FeignException.errorStatus("CertificateServiceClient#call", response);
    }
}
