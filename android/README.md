# Nilma Portador (Android)

App nativo do portador (office boy), separado do Entregas. Faz só a **Rota**:
ver as paradas, ir até o cliente, colher assinatura ou foto e confirmar. Usa o
**mesmo Firestore** do Entregas (`entregas-2e5e2`), o mesmo login (nome e
senha) e as mesmas regras de segurança. Não muda nada no site nem no banco.

## O que faz

- **Entrar** com o nome e a senha do Entregas (`João Silva` → `joao.silva@nilma.local`).
  Fica logado. **Ver demonstração** abre com dados de exemplo e não grava nada
  (é o `?demo=1` do site).
- **Rota**: tudo que está `pendente`, na mesma ordem do site:
  1. o que alguém arrastou (`ordemRota`);
  2. a rota fixa do escritório (`config/rotaPadrao`);
  3. quem entrou primeiro.

  Quem não tem posição entra depois da parada mais perto. Empresas aglutinadas
  (`grupoLocal`) e entregas repetidas do mesmo cliente viram uma parada só.
  Cada parada mostra:
  - os avisos de fora do horário, dia de entrega e 2ª tentativa;
  - o sininho de lembrete;
  - a busca e o filtro de região.
- **Abrir a rota no Google Maps**, em trechos de 10 paradas.
- **Organizar a ordem** com setas. Grava `ordemRota` pra rota inteira, igual a
  arrastar no site.
- **Parada**: endereço, referência, horário, dias de entrega, os botões Ir,
  Ligar e WhatsApp, os lembretes e os documentos com os valores.
- **Confirmar**, com as mesmas exigências do site:
  - assinatura com o dedo e/ou foto (câmera ou galeria);
  - o GPS é registrado;
  - quem recebeu, com sugestões dos nomes de antes;
  - não entregue pede motivo (um toque) e foto;
  - entregue sem assinatura pede foto;
  - honorário pago por Pix pede foto e mostra o QR do Pix do escritório;
  - uma parada com várias entregas confirma todas de uma vez, com a opção de
    desmarcar.
- **Depois de confirmar**:
  - "Não esqueça de falar com o cliente": Falei, Deixar pra próxima ou um
    lembrete novo;
  - "Tentar de novo?", depois de uma não entregue;
  - o app aprende onde o cliente fica, com a mesma regra de distância do site;
  - avisa quando você estava longe do endereço cadastrado.
- **Link do cliente** (`portais`): grava o comprovante e atualiza a cópia das
  entregas, igual ao `portalMudou_` do site, por uma fila guardada no aparelho.
- **Sem sinal**: a confirmação vai num lote só (entrega e comprovante juntos),
  fica no aparelho e sobe sozinha quando o sinal voltar. Se o servidor recusar
  depois, aparece uma faixa vermelha.

Cada regra do app aponta, num comentário, a linha do `entregas.html` de onde
saiu. Se mudar lá, tem que mudar aqui. Os testes ajudam: o código Pix, por
exemplo, é conferido contra o gerado pelo próprio site.

## Organização

```
app/src/main/java/br/com/nilma/portador/
  dominio/   regras puras, sem Android: ordem da rota, avisos, exigências da
             confirmação, Pix, link do cliente, links do Maps/WhatsApp
  dados/     Firestore (RepositorioFirestore), demonstração (RepositorioDemo),
             login (Sessao), GPS e imagens (Dispositivo), memória do aparelho
  ui/        telas em Jetpack Compose: entrada, rota, parada, confirmar; tema
             com as cores do nilma-ui.css
app/src/test/  testes das regras (JUnit) e prints das telas (Paparazzi)
```

## Compilar

É preciso o JDK 17+ e o Android SDK (platform 35). Com o Android Studio, abra a
pasta `android/`. Pela linha de comando:

```bash
cd android
echo "sdk.dir=/caminho/do/Android/Sdk" > local.properties
./gradlew testDebugUnitTest      # testes das regras
./gradlew assembleRelease        # app/build/outputs/apk/release/app-release.apk
./gradlew recordPaparazziDebug   # prints em app/src/test/snapshots/images
```

O APK de release ainda é assinado com a **chave de debug**. Pra atualizar o app
sem desinstalar, toda versão precisa da mesma chave. Antes de distribuir pra
equipe, crie uma chave própria e guarde fora do repositório (ele é público):
`keytool -genkeypair -v -keystore nilma-portador.jks -alias portador -keyalg RSA -keysize 2048 -validity 10000`.
Depois troque o `signingConfig` em `app/build.gradle.kts`.

## O que ainda não faz (e o site faz)

- Notificação push (FCM). O app Android precisa ser registrado no projeto
  Firebase pra ter o `google-services.json`.
- Assinatura no celular do cliente (QR / `assinaturas`).
- Ler o código de barras da guia pra achar a parada.
- Os cartões Atestados, Vencendo, Protocolos e Recados da aba Rota.
- Montar rota nova (Preparar rota), editar ou excluir parada. Isso continua no
  site.
