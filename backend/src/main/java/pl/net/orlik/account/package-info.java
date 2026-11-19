/**
 * Platform accounts: identity from Keycloak ({@code sub}, e-mail), the signed-in user ({@link CurrentAccount})
 * and the platform operator role. Also the HTTP security setup — Spring Security only authenticates the token;
 * access rules live in the platform's database and its authorization component.
 */
package pl.net.orlik.account;
