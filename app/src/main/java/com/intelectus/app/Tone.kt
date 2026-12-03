package com.intelectus.app

enum class Tone(val label: String, val instruction: String) {
    INTELECTUAL(
        "Intelectual",
        "Intelectual e culto: vocabulário rico e preciso, frases bem construídas, " +
            "elegante sem ser pedante nem difícil de entender."
    ),
    ROMANTICO(
        "Romântico",
        "Romântico e afetuoso: carinhoso, poético na medida certa, transmitindo admiração e cuidado, sem exageros melosos."
    ),
    NATURAL(
        "Natural",
        "Natural e espontâneo: como uma conversa normal de WhatsApp entre pessoas próximas, simples e leve."
    ),
    FILOSOFICO(
        "Filosófico",
        "Filosófico e reflexivo: traz uma reflexão breve ou uma ideia profunda ligada ao assunto, sem perder a naturalidade."
    ),
    HUMORISTICO(
        "Humorístico",
        "Bem-humorado: espirituoso e leve, com uma tirada inteligente, sem ser grosseiro nem ofensivo."
    ),
    FORMAL(
        "Formal",
        "Formal e respeitoso: linguagem cuidadosa e cortês, adequada a trabalho ou a pessoas que merecem cerimônia."
    );

    companion object {
        fun fromName(name: String?): Tone = values().firstOrNull { it.name == name } ?: INTELECTUAL
    }
}
