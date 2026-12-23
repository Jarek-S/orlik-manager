<#-- The application's top bar and footer around the form (frontend/src/app/app.html). Keycloak calls this macro at the
     end of <main>; css/orlik.css puts both in their places and hides Keycloak's header and language list. -->
<#macro content>
<div class="orlik-bar">
  <a class="orlik-brand" href="${properties.webUrl}">
    <img src="${url.resourcesPath}/img/favicon.svg" alt="" width="32" height="32">
    <span>Orlik Manager</span>
  </a>
  <#if realm.internationalizationEnabled && (locale.supported)?? && locale.supported?size gt 1>
  <nav class="orlik-languages" aria-label="${msg("orlikLanguage")}">
    <#-- By the code backwards: PL, EN, DE, the order in the application -->
    <#list locale.supported?sort_by("languageTag")?reverse as l>
    <a href="${l.url}" lang="${l.languageTag}" title="${l.label}"<#if l.languageTag == locale.currentLanguageTag> aria-current="true"</#if>>${l.languageTag?upper_case}</a>
    </#list>
  </nav>
  </#if>
</div>
<div class="orlik-footer">
  <a href="${properties.webUrl}/privacy">${msg("orlikPrivacy")}</a>
  <a href="${properties.webUrl}/terms">${msg("orlikTerms")}</a>
  <span>${msg("orlikContact")}: <a id="orlik-contact" class="orlik-contact"></a></span>
</div>
<script>
  // Joined in the browser, not as one string in the page (like the application's ContactEmail)
  (function (link) {
    link.textContent = ["${properties.contactUser}", "${properties.contactDomain}"].join("@");
    link.href = "mailto:" + link.textContent;
  })(document.getElementById("orlik-contact"));
</script>
</#macro>
