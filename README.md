<div align="center">

# 📦 Crusoé Foods

**Controle Inteligente de Movimentação Diária de Paletes, Lotes, Estoque de Caixas e Segurança**

<p>
  <img src="https://img.shields.io/badge/Vers%C3%A3o-1.3.0-006D77?style=for-the-badge&logo=android&logoColor=white" alt="Versão 1.3.0" />
  <img src="https://img.shields.io/badge/Android-7.0%2B_(API_24)-3DDC84?style=for-the-badge&logo=android&logoColor=black" alt="Android 7.0+" />
  <img src="https://img.shields.io/badge/Kotlin-2.2-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
</p>

<br/>

<a href="https://github.com/byhenriquesilva/CrusoeFoods/releases/download/1.3.0/CrusoeFoods.apk">
  <img src="https://img.shields.io/badge/%F0%9F%93%A5%20Baixar%20a%20%C3%BAltima%20vers%C3%A3o-v1.3.0%20(APK)-006D77?style=for-the-badge&logo=android&logoColor=white&labelColor=0F4C5C" alt="📥 Baixar a última versão" height="46" />
</a>

<br/>

Aplicativo Android desenvolvido para agilizar o registro diário de **Saídas** e **Retornos** de paletes por turno e setor, o controle completo de **Estoque de Caixas por Rua**, leitura de código de barras **SSCC / GS1-128 offline**, **modo de escaneamento contínuo**, exportação completa exclusivamente em **Excel (.xlsx)**, operação **offline-first** com transações atômicas, **autorização de novas contas pelo DEV** e auditoria protegida em camadas.

</div>

---

## ✨ Funcionalidades Principais

| Recurso | Descrição |
| :--- | :--- |
| 🔐 **Login Google com Aprovação de Novas Contas** | Contas já cadastradas continuam acessando normalmente. Ao entrar com o Google pela primeira vez, a nova conta fica em **Aguardando autorização** até que o **DEV** aprove ou recuse. Se recusada, o usuário pode solicitar acesso novamente. Contas conectadas nunca são apagadas: o DEV pode **revogar o acesso** (exibindo a tela *Acesso restringido* ao usuário) e **restaurá-lo** quando desejar, preservando todos os registros. |
| 🛡️ **Painel DEV Completo (Aba DEV)** | Exclusivo da conta DEV . Reúne 4 áreas: **Lixeira** (itens ocultados por exclusão segura, com restauração e reaplicação automática opcional no estoque de caixas), **Acessos** (aprovar/recusar solicitações pendentes, revogar e restaurar contas), **App** (histórico de alterações com opção de reverter) e **Servidor** (trilha imutável gravada exclusivamente por Cloud Functions). |
| 🧱 **Estoque de Caixas por Rua & Produtos Filtrados** | Controle de entradas, saídas, retornos e transferências entre ruas com exibição exclusiva de produtos da etiqueta **Caixas**. Paletes retornados da produção são tratados como paletes independentes (não somam com outros). Na **Saída**, escolha exatamente a rua de onde retirar (apenas ruas com o SKU disponível, sem FIFO automático) e o destino (**Produção** por padrão ou **CD**). No **Retorno**, o app pré-seleciona uma rua com o mesmo SKU, exibe o saldo daquele SKU por rua e oferece a opção **Não devolver ao estoque** com campo opcional de observação. |
| 🏗️ **Porta-Paletes WMS (Rótulos e Insumos)** | Gestão visual de porta-paletes nas abas **Rótulos** e **Insumos** (esta restrita às categorias **Insumos** e **Outros**). Conta com **3 níveis de visualização** (**Minimapa**, **Compacto** e **Detalhado** com SKU e quantidade), inspetor rápido para celular e **lista numérica de endereços** (`2-23-3`, `2-24-3`, …) abaixo do minimapa. |
| ⚡ **Transações Atômicas no Estoque** | Baixas, retornos, estornos e transferências entre ruas utilizam **transações atômicas do Firestore** quando há conexão (com fallback automático offline), evitando conflito de saldo se duas contas movimentarem o mesmo palete simultaneamente. |
| 🔒 **Exclusão Segura & Auditoria Completa** | Registros, lançamentos, ruas, caixas, porta-paletes, produtos, categorias e setores não são apagados fisicamente — apenas ocultados (*soft delete*). Na subcoleção `caixas`, baixa total e transferência entre ruas encerram o palete com status (`ATIVO`, `ESGOTADO`, `TRANSFERIDO` ou `EXCLUIDO`). Exclusões físicas ficam bloqueadas para usuários comuns nas regras do banco, e todas as movimentações, edições e exclusões do app ficam registradas no histórico completo de auditoria. |
| 🧾 **Auditoria de Servidor (Cloud Functions v2)** | Estrutura pronta em `functions/src/index.ts` com gatilhos `onDocumentWritten` que gravam logs imutáveis na coleção `auditoria_servidor`, totalmente bloqueada contra criação, edição ou exclusão vindas do aplicativo (mesmo pela conta DEV). Para ativá-la no Firebase, publique a pasta `functions/` (`firebase deploy --only functions`, requer plano Blaze). |
| 📊 **Relatórios Completos em Excel (.xlsx)** | Exportação padronizada exclusivamente em **Excel** (opção Word removida) e filtrada para incluir apenas itens visíveis/ativos. Na aba **Registros Diários**, gere relatórios individuais ou consolidados (Dia, Semana ou Mês). Nas abas **Caixas**, **Rótulos** e **Insumos**, gere planilhas de **Estoque Atual** e **Movimentações** com responsável, dia, horário, quantidade e paletes. |
| 🔄 **Modo de Escaneamento Contínuo & Setorização** | Botão minimalista apenas com símbolo ao lado do flash para ler vários paletes seguidos (câmera, **Galeria** ou código **SSCC**) e revisar em lote antes de confirmar. Campos completos de palete e o botão **Escanear** ficam restritos ao setor **Despaletização**; nos demais setores (ex.: Encaixotamento, Cozinha), o formulário exibe somente **SKU, Descrição, Lote, Quantidade e Destino**. |
| 🏷️ **Leitura Instantânea de Código de Barras (SSCC) Offline** | Leitura ao vivo via **ML Kit + CameraX** para códigos **SSCC / GS1-128** sem precisar de internet. Valida duplicidade na hora, reconhece paletes no histórico local para preenchimento em 1 toque e conta com **OCR local offline** como fallback. |
| 📅 **Registros Diários, Edição de Data & Busca Inteligente** | Organização por **Dia, Semana (domingo a sábado), Mês e Ano** com edição da data de criação/referência do registro e filtros combinados por conta, turno, setor, data e tipo de movimentação. Busca tolerante a acentos, múltiplas palavras e erros leves de digitação. |
| 📶 **Offline-First com Indicador Discreto** | Funciona sem internet no galpão, salvando localmente e sincronizando ao reconectar. Uma pílula discreta no canto da tela mostra o estado atual (*Sincronizado*, *Enviando…* ou *Offline* com contagem de pendências), sem poluir a interface. |
| 🔄 **Atualizador Integrado** | Verifica e baixa novas versões diretamente pelas *Releases* do GitHub dentro do próprio aplicativo. |

---

## 🛠️ Tecnologias & Arquitetura

<div align="center">

| Categoria | Tecnologias |
| :--- | :--- |
| **Linguagem** | ![Kotlin](https://img.shields.io/badge/-Kotlin-7F52FF?style=flat-square&logo=kotlin&logoColor=white) |
| **Interface (UI)** | ![Jetpack Compose](https://img.shields.io/badge/-Jetpack%20Compose-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white) ![Material Design 3](https://img.shields.io/badge/-Material%203-006D77?style=flat-square&logo=materialdesign&logoColor=white) |
| **Câmera, Barcode & IA** | ![CameraX](https://img.shields.io/badge/-CameraX-3DDC84?style=flat-square&logo=android&logoColor=black) ![ML Kit](https://img.shields.io/badge/-ML%20Kit%20(Barcode%20%26%20OCR%20Offline)-34A853?style=flat-square&logo=google&logoColor=white) ![Gemini](https://img.shields.io/badge/-Firebase%20AI%20Logic_(Gemini)-8E75B2?style=flat-square&logo=googlegemini&logoColor=white) |
| **Backend & Segurança** | ![Firebase](https://img.shields.io/badge/-Cloud%20Firestore-FFCA28?style=flat-square&logo=firebase&logoColor=black) ![Firebase Auth](https://img.shields.io/badge/-Firebase%20Auth-FF9100?style=flat-square&logo=firebase&logoColor=white) ![Cloud Functions](https://img.shields.io/badge/-Cloud%20Functions%20v2-4285F4?style=flat-square&logo=firebase&logoColor=white) ![App Check](https://img.shields.io/badge/-App%20Check-0F4C5C?style=flat-square&logo=googlecloud&logoColor=white) |
| **Relatórios & Build** | ![Excel](https://img.shields.io/badge/-OOXML%20Excel%20(.xlsx)-217346?style=flat-square&logo=microsoftexcel&logoColor=white) ![Gradle](https://img.shields.io/badge/-Gradle%20Kotlin%20DSL-02303A?style=flat-square&logo=gradle&logoColor=white) |

</div>

---

## 📝 Novidades da Versão 1.3.0

- **Nova aba Insumos (WMS):** mesma estrutura visual de porta-paletes da aba Rótulos, aceitando apenas produtos das categorias **Insumos** e **Outros**.
- **Representação profissional do porta-palete em 3 níveis:** alternância entre **Minimapa**, **Compacto** e **Detalhado** (com SKU e quantidade), estrutura metálica realista, inspetor rápido para celular e **lista numérica de endereços** (`2-23-3`, `2-24-3`, …) logo abaixo do minimapa.
- **Histórico completo de auditoria:** registra todas as criações, edições, exclusões, restaurações, duplicações, transferências e bloqueios feitos em qualquer área do app.
- **Exclusão segura universal (Lixeira):** aplicada também aos porta-paletes, com restauração pelo Painel DEV e bloqueio de exclusão definitiva para usuários comuns.
- **Edição da data do registro diário:** permite alterar a data de criação/referência de registros existentes.
- **Planilhas Excel limpas:** itens excluídos ou ocultados (registros, lançamentos, ruas, caixas e porta-paletes) não aparecem mais nas exportações.
- **Correções:**
  - Edições feitas na tela de revisão do escaneamento contínuo (como ajustar a quantidade) agora são salvas corretamente na lista.
  - Mensagem de dados sincronizados posicionada corretamente, sem aparecer sobre o meio da tela.
  - Teclado não abre mais indevidamente durante o escaneamento.

> **Importante:** usuários em versões anteriores podem receber `PERMISSION_DENIED` ao tentar excluir itens devido às novas regras de exclusão segura. Atualize todos os dispositivos para a **v1.3.0**.

---

## 📲 Instalação no Android

<div align="center">

<a href="https://github.com/byhenriquesilva/CrusoeFoods/releases/download/1.3.0/CrusoeFoods.apk">
  <img src="https://img.shields.io/badge/%F0%9F%93%A5%20BAIXAR%20CRUSOEFOODS.APK-v1.3.0-047857?style=for-the-badge&logo=android&logoColor=white&labelColor=1E293B" alt="Baixar CrusoeFoods.apk v1.3.0" height="44" />
</a>

</div>

<br/>

1. Toque no botão **Baixar a última versão** acima para fazer o download do `CrusoeFoods.apk`.
2. No celular, abra o arquivo baixado e permita a instalação de fontes desconhecidas se solicitado.
3. Faça login com sua **Conta Google** — se for o primeiro acesso, aguarde a aprovação do administrador DEV.

---

## ⚙️ Requisitos Técnicos (Desenvolvimento)

- **Android Studio** (AGP 9.1+ / Kotlin 2.2+)
- **Min SDK:** 24 (Android 7.0 Nougat) &nbsp;|&nbsp; **Target SDK:** 36
- **Firebase:** Firestore, Authentication (Google Sign-In), App Check e Firebase AI Logic habilitados no projeto
- **Opcional (Auditoria de Servidor):** Node.js 20 e plano Blaze ativo para executar `firebase deploy --only functions`

---

<div align="center">

<br/>

*"Transformando ideias em código, um projeto de cada vez."*

Se este projeto foi útil para você, deixe uma ⭐ no repositório!

<br/>

Feito com 💚 por <a href="https://github.com/byhenriquesilva"><strong>Henrique Silva</strong></a>

</div>
