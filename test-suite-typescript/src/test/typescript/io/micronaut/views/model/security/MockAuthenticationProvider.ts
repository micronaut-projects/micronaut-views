import { HttpRequest } from "java:io.micronaut.http";
import { AuthenticationRequest, AuthenticationResponse } from "java:io.micronaut.security.authentication";
import { HttpRequestAuthenticationProvider } from "java:io.micronaut.security.authentication.provider";
import { Singleton } from "java:jakarta.inject";

@Singleton
export class MockAuthenticationProvider implements HttpRequestAuthenticationProvider.Required {

    authenticate(httpRequest: HttpRequest<any> | null, authenticationRequest: AuthenticationRequest<string, string>): AuthenticationResponse {
        return AuthenticationResponse.success(authenticationRequest.getIdentity(), { email: "john@email.com" });
    }
}
