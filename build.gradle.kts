// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false

    // buildSrc plugin (SecretScanPlugin)
    // Observação: este plugin interno pode não estar disponível em ambientes isolados (ex.: build no Docker).
    // Para não quebrar o build do container, ele passa a ser opcional.
    // id("SecretScanPlugin")

    // Relatório de dependências (base para auditoria/licenças)
    id("project-report")
}

// Tenta aplicar o SecretScanPlugin apenas quando ele existir no classpath.
// (em ambientes locais/CI onde buildSrc estiver disponível)
runCatching {
    apply(plugin = "SecretScanPlugin")
}
