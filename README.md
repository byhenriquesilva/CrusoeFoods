<div align="center">

# 📦 Crusoé Foods

**Controle Inteligente de Movimentação Diária de Paletes, Lotes e Estoque**

<p>
  <img src="https://img.shields.io/badge/Vers%C3%A3o-1.1.10-006D77?style=for-the-badge&logo=android&logoColor=white" alt="Versão 1.1.10" />
  <img src="https://img.shields.io/badge/Android-7.0%2B_(API_24)-3DDC84?style=for-the-badge&logo=android&logoColor=black" alt="Android 7.0+" />
  <img src="https://img.shields.io/badge/Kotlin-2.2-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
</p>

<br/>

<a href="https://github.com/byhenriquesilva/CrusoeFoods/releases/download/1.1.10/CrusoeFoods.apk">
  <img src="https://img.shields.io/badge/%F0%9F%93%A5%20Baixar%20a%20%C3%BAltima%20vers%C3%A3o-v1.1.10%20(APK)-006D77?style=for-the-badge&logo=android&logoColor=white&labelColor=0F4C5C" alt="📥 Baixar a última versão" height="46" />
</a>

<p>
  <sub>
    <a href="https://github.com/byhenriquesilva/CrusoeFoods/releases/download/1.1.10/CrusoeFoods.apk">📥 Download direto: <strong>CrusoeFoods.apk (v1.1.10)</strong></a>
    &nbsp;•&nbsp;
    <a href="https://github.com/byhenriquesilva/CrusoeFoods/releases">📋 Ver todas as versões</a>
  </sub>
</p>

<br/>

Aplicativo Android desenvolvido para agilizar o registro diário de **Saídas** e **Retornos** de paletes por turno e setor, com tela de scanner **Escanear** simplificada (câmera ao vivo e **Galeria**), **modo de escaneamento contínuo minimalista com revisão em lote**, **leitura instantânea de código de barras SSCC / GS1-128 offline**, organização por **dia, semana (domingo a sábado), mês e ano**, exportação individual ou **consolidada em Excel**, operação offline-first e gestão visual de cargos.

</div>

---

## ✨ Funcionalidades Principais

| Recurso | Descrição |
| :--- | :--- |
| 🔄 **Modo de Escaneamento Contínuo** | Botão minimalista apenas com símbolo posicionado ao lado do **flash**, com a mesma animação de transição: exibe um **ícone de ciclo** na cor da paleta ativa da tela quando ligado e **branco cortado** por um traço diagonal quando desativado. Permite ler vários paletes seguidos (câmera, **Galeria** ou código **SSCC**) em uma fila temporária e abrir ao final uma tela de **revisão em lote** para conferir, **editar** ou **excluir** leituras antes de confirmar todas no registro. |
| 📷 **Scanner "Escanear" (Câmera + Galeria)** | Interface limpa intitulada **Escanear**, com botão central de captura pela câmera ao vivo e importação de fotos pela **Galeria** (com validação e retorno explícito de erro). Preenche automaticamente **SKU, Lote, Descrição, Quantidade, Nº de Ordem, MP, Nº Prensa, Data/Hora de Fabricação, PAL. MP, SSCC e Código de Barras**, combinando código de barras, OCR e IA. |
| 🏷️ **Leitura Instantânea de Código de Barras (SSCC) Offline** | Leitura ao vivo na câmera via **ML Kit + CameraX** para códigos **SSCC / GS1-128** (mesmo sem internet ou com sinal fraco). Valida duplicidade na hora, reconhece paletes já movimentados no histórico local para **preenchimento/retorno em 1 toque**, extrai campos GS1-128 (`(00)`, `(10)`, `(37)`, `(241)`) e conta com **OCR local offline** como fallback automático ao capturar a folha. |
| 📅 **Registros Diários Organizados (Domingo a Sábado)** | Visualização por **Dia, Semana (domingo a sábado), Mês e Ano** com persistência da escolha do período e filtros combinados por **conta conectada**, turno, setor, data e presença de saídas/retornos. |
| 📦 **Catálogo, Setores & Agrupamento por SKU/Lote** | Busca inteligente tolerante a acentos, múltiplas palavras e pequenos erros de digitação, agrupamento automático por SKU e lote, duplicação rápida de paletes, visualização detalhada somente leitura, catálogo compartilhado de produtos e gerenciamento dinâmico de setores. |
| 📊 **Exportação Individual e Consolidada (.xlsx / .docx)** | Exporte um registro individual (turno/setor) em **Excel** ou **Word**, ou toque no ícone de planilha nos cabeçalhos de **Dia Completo, Semana ou Mês** para gerar uma **planilha Excel consolidada** reunindo **todos os setores e turnos** em um único arquivo com 4 abas (*Relatório Geral*, *Resumo por Setor e Turno*, *Resumo por SKU e Lote* e *Totais por Produto*), fórmulas automáticas e filtros. |
| 📶 **Offline-First com Sincronização** | Funciona sem internet no chão de fábrica, salvando localmente e sincronizando automaticamente com a nuvem assim que a conexão volta. |
| 🔐 **Login Google & Gestão Visual de Cargos** | Autenticação com Conta Google, alternância e filtro por contas conectadas, e painel visual com legenda de níveis e cartão dedicado para atribuição de permissões (`DEV`, `ADMIN` e `USUÁRIO`). |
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

<a href="https://github.com/byhenriquesilva/CrusoeFoods/releases/download/1.1.10/CrusoeFoods.apk">
  <img src="https://img.shields.io/badge/%F0%9F%93%A5%20BAIXAR%20CRUSOEFOODS.APK-v1.1.10-047857?style=for-the-badge&logo=android&logoColor=white&labelColor=1E293B" alt="Baixar CrusoeFoods.apk v1.1.10" height="44" />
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
