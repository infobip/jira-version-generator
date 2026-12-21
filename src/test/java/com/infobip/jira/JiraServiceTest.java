/**
 * # Copyright 2016 Infobip
 * #
 * # Licensed under the Apache License, Version 2.0 (the "License");
 * # you may not use this file except in compliance with the License.
 * # You may obtain a copy of the License at
 * #
 * # http://www.apache.org/licenses/LICENSE-2.0
 * #
 * # Unless required by applicable law or agreed to in writing, software
 * # distributed under the License is distributed on an "AS IS" BASIS,
 * # WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * # See the License for the specific language governing permissions and
 * # limitations under the License.
 */
package com.infobip.jira;

import com.atlassian.applinks.api.*;
import com.atlassian.sal.api.net.Request.MethodType;
import com.atlassian.sal.api.net.ResponseException;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.*;
import org.mockito.junit.MockitoJUnitRunner;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.BDDMockito.given;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;

@RunWith(MockitoJUnitRunner.class)
public class JiraServiceTest {

    @InjectMocks
    private JiraService jiraService;

    @Mock
    private ApplicationLinkService applicationLinkService;

    @Mock
    private ApplicationLink jiraApplicationLink;

    @Mock
    private ApplicationLinkRequestFactory applicationLinkRequestFactory;

    @Mock
    private ApplicationLinkRequest applicationLinkRequest;

    @Before
    public void setUp() throws CredentialsRequiredException {

        given(applicationLinkService.getPrimaryApplicationLink(any())).willReturn(jiraApplicationLink);
        given(jiraApplicationLink.createAuthenticatedRequestFactory()).willReturn(applicationLinkRequestFactory);
        given(applicationLinkRequestFactory.createRequest(any(), anyString())).willReturn(applicationLinkRequest);
        given(applicationLinkRequest.setHeader(any(), any())).willReturn(applicationLinkRequest);
        given(applicationLinkRequest.setRequestBody(any())).willReturn(applicationLinkRequest);
    }

    @Test
    public void shouldFindJiraVersion() throws CredentialsRequiredException, ResponseException {

        givenReturnedJson("[\n" +
                "    {\n" +
                "        \"self\": \"https://example.atlassian.net/rest/api/2/version/11780\",\n" +
                "        \"id\": \"11780\",\n" +
                "        \"name\": \"2.0.0\",\n" +
                "        \"archived\": false,\n" +
                "        \"released\": true,\n" +
                "        \"releaseDate\": \"2014-03-03\",\n" +
                "        \"projectId\": 10901\n" +
                "    }\n" +
                "]");

        SerializedVersion actual = jiraService.findVersion(new ProjectKey("TEST"), "2.0.0").orElse(null);

        then(actual).isEqualTo(new SerializedVersion("11780", "2.0.0", 10901L, LocalDate.of(2014, 3, 3), true));
    }

    @Test
    public void shouldCreateJiraVersionUsingProjectId() throws ResponseException, CredentialsRequiredException {

        givenReturnedJson("{\"id\":\"10901\",\"key\":\"TEST\",\"name\":\"Test project\"}",
                          "{\"id\":\"11780\",\"name\":\"1.0.0\",\"released\":false,\"projectId\":10901}");

        SerializedVersion actual = jiraService.createJiraVersion(new ProjectKey("TEST"), "1.0.0");

        then(actual).isEqualTo(new SerializedVersion("11780", "1.0.0", 10901L, null, false));
        BDDMockito.then(applicationLinkRequestFactory).should().createRequest(MethodType.GET, "/rest/api/2/project/TEST");
        thenShouldSendRequest(MethodType.POST, "/rest/api/2/version", "{\"name\":\"1.0.0\",\"projectId\":10901}");
    }

    @Test
    public void shouldEscapeVersionNameWhenCreatingJiraVersion() throws ResponseException, CredentialsRequiredException {

        givenReturnedJson("{\"id\":\"10901\",\"key\":\"TEST\"}",
                          "{\"id\":\"11780\",\"name\":\"1.0.0 \\\"beta\\\"\",\"projectId\":10901}");

        jiraService.createJiraVersion(new ProjectKey("TEST"), "1.0.0 \"beta\"");

        thenShouldSendRequest(MethodType.POST, "/rest/api/2/version", "{\"name\":\"1.0.0 \\\"beta\\\"\",\"projectId\":10901}");
    }

    @Test
    public void shouldReleaseVersion() throws CredentialsRequiredException {

        jiraService.releaseVersion(new SerializedVersion("11780", "2.0.0", 10901L, null, false), LocalDate.of(2016, 1, 1));

        thenShouldSendRequest(MethodType.PUT, "/rest/api/2/version/11780", "{\"released\":true,\"releaseDate\":\"2016-01-01\"}");
    }

    @Test
    public void shouldAddVersionToIssuesById() throws CredentialsRequiredException {

        ProjectKey projectKey = new ProjectKey("TEST");
        SerializedVersion version = new SerializedVersion("11780", "1.0.0", 10901L, null, false);

        jiraService.addVersionToIssues(version, List.of(new IssueKey(projectKey, new IssueId("1")),
                                                        new IssueKey(projectKey, new IssueId("2"))));

        String expectedBody = "{\"update\":{\"fixVersions\":[{\"add\":{\"id\":\"11780\"}}]}}";
        BDDMockito.then(applicationLinkRequestFactory).should().createRequest(MethodType.PUT, "/rest/api/2/issue/TEST-1");
        BDDMockito.then(applicationLinkRequestFactory).should().createRequest(MethodType.PUT, "/rest/api/2/issue/TEST-2");
        BDDMockito.then(applicationLinkRequest).should(Mockito.times(2)).setRequestBody(expectedBody);
    }

    private void thenShouldSendRequest(MethodType methodType, String url, String body) throws CredentialsRequiredException {

        BDDMockito.then(applicationLinkRequestFactory).should().createRequest(methodType, url);
        BDDMockito.then(applicationLinkRequest).should().setRequestBody(body);
    }

    private void givenReturnedJson(String json, String... nextJsons) throws ResponseException {

        given(applicationLinkRequest.execute()).willReturn(json, nextJsons);
    }
}
