# Figurou

App Android que transforma fotos e vídeos em figurinhas do WhatsApp e adiciona direto no WhatsApp.

## O que faz

- **Foto → Figurinha**: recorte com gesto (arrastar e pinça), forma (arredondada, círculo, coração, quadrada), filtro, contorno branco, legenda e emojis.
- **Foto animada**: aplica um efeito em loop (pulso, balanço, pulo, giro, tremor).
- **Vídeo animado**: usa um trecho de até 5 s de um vídeo.
- Organiza tudo em pacotes e tem o botão **Adicionar ao WhatsApp** (WhatsApp e WhatsApp Business).

## Regras do WhatsApp que o app já cuida

| Tipo | Formato | Limite |
|---|---|---|
| Estática | WebP 512x512 | 100 KB |
| Animada | WebP animado 512x512 | 500 KB, até 10 s |
| Pacote | 3 a 30 figurinhas, todas do mesmo tipo (estáticas ou animadas) | ícone de bandeja 96x96 |

Figurinha **com som não existe** no WhatsApp: o formato não tem áudio.

## Como baixar o APK

O GitHub Actions compila sozinho a cada push na branch `main`.

1. Abra a aba **Releases** do repositório (pelo celular mesmo).
2. Baixe o arquivo `Figurou.apk` da release **latest**.
3. Abra o arquivo e permita "instalar apps desconhecidos" quando o Android pedir.

Também dá pra rodar o build na mão: aba **Actions** → **Build APK** → **Run workflow**.

## Compilar localmente

Abra a pasta no Android Studio (JDK 17) e rode o app. Ou, com Gradle 8.9 instalado:

```
gradle assembleDebug
```

O APK sai em `app/build/outputs/apk/debug/`.

## Como funciona por dentro

- O Android só grava WebP de um quadro. Pra animar, o app gera cada quadro, extrai os dados de imagem e monta o contêiner WebP animado (VP8X + ANIM + ANMF) em Kotlin puro (`WebpEncoder.kt`).
- Se a animação passa de 500 KB, o app reduz a qualidade e, se precisar, corta quadros até caber.
- O `StickerContentProvider` segue o contrato oficial do WhatsApp (metadados, lista de figurinhas e arquivos).
