<div align="center">

# 📦 Crusoé Foods

**Controle Inteligente de Movimentação Diária de Paletes, Lotes e Estoque**

<p>
  <img src="https://img.shields.io/badge/Vers%C3%A3o-1.1.9-006D77?style=for-the-badge&logo=android&logoColor=white" alt="Versão 1.1.9" />
  <img src="https://img.shields.io/badge/Android-7.0%2B_(API_24)-3DDC84?style=for-the-badge&logo=android&logoColor=black" alt="Android 7.0+" />
  <img src="https://img.shields.io/badge/Kotlin-2.2-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
</p>

<br/>

<a href="https://github.com/byhenriquesilva/CrusoeFoods/releases/download/1.1.9/CrusoeFoods.apk">
  <img src="https://img.shields.io/badge/%F0%9F%93%A5%20Baixar%20a%20%C3%BAltima%20vers%C3%A3o-v1.1.9%20(APK)-006D77?style=for-the-badge&logo=android&logoColor=white&labelColor=0F4C5C" alt="📥 Baixar a última versão" height="46" />
</a>

<p>
  <sub>
    <a href="https://github.com/byhenriquesilva/CrusoeFoods/releases/download/1.1.9/CrusoeFoods.apk">📥 Download direto: <strong>CrusoeFoods.apk (v1.1.9)</strong></a>
    &nbsp;•&nbsp;
    <a href="https://github.com/byhenriquesilva/CrusoeFoods/releases">📋 Ver todas as versões</a>
  </sub>
</p>

<br/>

Aplicativo Android desenvolvido para agilizar o registro diário de **Saídas** e **Retornos** de paletes por turno e setor, com scanner inteligente por câmera, **leitura instantânea de código de barras SSCC / GS1-128 offline**, operação offline com sincronização automática e geração de relatórios formatados em Excel e Word.

</div>

---

## ✨ Funcionalidades Principais

| Recurso | Descrição |
| :--- | :--- |
| 🏷️ **Leitura Instantânea de Código de Barras (SSCC) Offline** | Leitura ao vivo na câmera via **ML Kit + CameraX** para códigos **SSCC / GS1-128** (mesmo sem internet ou com sinal fraco). Valida duplicidade na hora, reconhece paletes já movimentados no histórico local para **preenchimento/retorno em 1 toque**, extrai campos GS1-128 (`(00)`, `(10)`, `(37)`, `(241)`) e conta com **OCR local offline** como fallback automático ao capturar a folha. |
| 📷 **Scanner de Folha de Palete** | Captura a folha pela câmera e preenche automaticamente **SKU, Lote, Descrição, Quantidade, Nº de Ordem, MP, Nº Prensa, Data/Hora de Fabricação, PAL. MP, SSCC e Código de Barras**, combinando leitura por código de barras e IA/OCR. |
| 📅 **Registros Diários Organizados** | Visualização por **Dia, Semana, Mês e Ano**, com filtros combinados por turno, setor, data e presença de saídas/retornos. |
| 📦 **Agrupamento por SKU e Lote** | Agrupamento automático de paletes por produto e lote, além de tela de visualização detalhada somente leitura para conferir todos os dados da folha. |
| 📊 **Exportação Profissional (.xlsx / .docx)** | Gera planilhas **Excel** com fórmulas automáticas, filtros e abas separadas (*Relatório Geral*, *Resumo por SKU e Lote* e *Totais por Produto*) e documentos **Word** formatados, prontos para compartilhar no WhatsApp ou e-mail. |
| 📶 **Offline-First com Sincronização** | Funciona sem internet no chão de fábrica, salvando localmente e sincronizando automaticamente com a nuvem assim que a conexão volta. |
| 🔐 **Login Google & Permissões por Cargo** | Autenticação com Conta Google, catálogo compartilhado de produtos e setores, e controle de acesso por tags (`DEV`, `ADMIN` e `USUÁRIO`). |
| 🔄 **Atualizador Integrado** | Verifica e baixa novas versões diretamente pelas *Releases* do GitHub dentro do próprio aplicativo. |

---

## 🛠️ Tecnologias & Arquitetura

<div align="center">

| Categoria | Tecnologias |
| :--- | :--- |
| **Linguagem** | ![Kotlin](https://img.shields.io/badge/-Kotlin-7F52FF?style=flat-square&logo=kotlin&logoColor=white) |
| **Interface (UI)** | ![Jetpack Compose](https://img.shields.io/badge/-Jetpack%20Compose-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white) ![Material Design 3](https://img.shields.io/badge/-Material%203-006D77?style=flat-square&logo=materialdesign&logoColor=white) |
| **Câmera, Barcode & IA** | ![CameraX](https://img.shields.io/badge/-CameraX-3DDC84?style=flat-square&logo=android&logoColor=black) ![ML Kit](https://img.shields.io/badge/-ML%20Kit%20(Barcode%20%26%20OCR%20Offline)-34A853?style=flat-square&logo=google&logoColor=white) ![Gemini](https://img.shields.io/badge/-Firebase%20AI%20Logic_(Gemini)-8E75B2?style=flat-square&logo=googlegemini&logoColor=white) |
| **Backend & Segurança** | ![Firebase](https://img.shields.io/badge/-Cloud%20Firestore-FFCA28?style=flat-square&logo=firebase&logoColor=black) ![Firebase Auth](https://img.shields.io/badge/-Firebase%20Auth-FF9100?style=flat-square&logo=firebase&logoColor=white) ![App Check](https://img.shields.io/badge/-App%20Check-0F4C5C?style=flat-square&logo=googlecloud&logoColor=white) |
| **Relatórios & Build** | ![Excel](https://img.shields.io/badge/-OOXML%20Excel%20(.xlsx)-217346?style=flat-square&logo=microsoftexcel&logoColor=white) ![Word](https://img.shields.io/badge/-OOXML%20Word%20(.docx)-2B579A?style=flat-square&logo=microsoftword&logoColor=white) ![Gradle](https://img.shields.io/badge/-Gradle%20Kotlin%20DSL-02303A?style=flat-square&logo=gradle&logoColor=white) |

</div>

---

## 📲 Instalação no Android

<div align="center">

<a href="https://github.com/byhenriquesilva/CrusoeFoods/releases/download/1.1.9/CrusoeFoods.apk">
  <img src="https://img.shields.io/badge/%F0%9F%93%A5%20BAIXAR%20CRUSOEFOODS.APK-v1.1.9-047857?style=for-the-badge&logo=android&logoColor=white&labelColor=1E293B" alt="Baixar CrusoeFoods.apk v1.1.9" height="44" />
</a>

</div>

<br/>

1. Toque no botão **Baixar a última versão** acima para fazer o download do `CrusoeFoods.apk`.
2. No celular, abra o arquivo baixado e permita a instalação de fontes desconhecidas se solicitado.
3. Faça login com sua **Conta Google** para sincronizar registros e usar o scanner de paletes.

---

## ⚙️ Requisitos Técnicos (Desenvolvimento)

- **Android Studio** (AGP 9.1+ / Kotlin 2.2+)
- **Min SDK:** 24 (Android 7.0 Nougat) &nbsp;|&nbsp; **Target SDK:** 36
- **Firebase:** Firestore, Authentication (Google Sign-In), App Check e Firebase AI Logic habilitados no projeto

---

<div align="center">

<br/>

*"Transformando ideias em código, um projeto de cada vez."*

Se este projeto foi útil para você, deixe uma ⭐ no repositório!

<br/>

Feito com 💚 por <a href="https://github.com/byhenriquesilva"><strong>Henrique Silva</strong></a>

</div>
