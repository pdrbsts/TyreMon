# TyreMon

Aplicação Android simples para monitorizar em tempo real a pressão e a temperatura dos pneus (TPMS) de veículos **Toyota**, através de um adaptador OBD-II Bluetooth compatível com **ELM327**.

## Funcionalidades

- **Visualização imediata dos 4 pneus:** mostra a pressão (em `bar`), o desvio em relação à pressão recomendada e a temperatura (em `°C`) de cada roda (`FL`, `FR`, `RL`, `RR`), com atualização automática a cada 5 segundos enquanto a aplicação está aberta.
- **Mapeamento automático de rodas:** consulta a centralina TPMS (`22 20 21`) para associar cada sensor à respetiva posição no veículo (com fallback para a ordem padrão caso não seja suportado).
- **Alerta de pressão baixa:** permite configurar a pressão recomendada a frio (`1,0` a `3,8 bar`, por omissão `2,30 bar`) e destaca a vermelho quando algum pneu desce mais de 10 % abaixo do valor definido.
- **Compatibilidade alargada com adaptadores ELM327:** utiliza comunicação Bluetooth SPP (RFCOMM) com tentativas automáticas de ligação (segura, insegura e canal 1) e endereçamento estendido manual (`ATCAF0`, header `750`, resposta `758`, endereço estendido `2A`), contornando limitações comuns em adaptadores como o Carista e clones ELM327.
- **Consola OBD integrada:** inclui atalhos rápidos (`INIT`, `Pressão`, `Temp.`, `IDs`, `ATRV`, `ATDP`) e envio manual de comandos, protegida por uma política só de leitura (`CommandPolicy`) que apenas permite comandos `AT` e pedidos de leitura (`21`/`22`).
- **Sem dependências externas:** escrita em Java puro sobre a API nativa do Android, sem bibliotecas de terceiros nem Gradle.

## Requisitos

- **Telemóvel:** Android 8.0 (API 26) ou superior com Bluetooth.
- **Adaptador OBD-II:** ELM327 Bluetooth (ex.: Carista ou equivalente SPP/RFCOMM) previamente emparelhado nas definições de Bluetooth do telemóvel.
- **Veículo:** Toyota com centralina TPMS acessível via protocolo CAN (`ATSP6`, cabeçalhos `750`/`758`, endereço estendido `2A`).

## Como usar

1. Ligue o adaptador ELM327 à porta OBD-II do veículo (com a ignição ligada) e emparelhe-o nas definições de Bluetooth do Android.
2. Abra o **TyreMon** e conceda a permissão de **Dispositivos próximos / Bluetooth**.
3. Toque em **Dispositivo** para selecionar o adaptador emparelhado.
4. (Opcional) Toque em **Pressão** para definir a pressão recomendada pelo fabricante do seu veículo.
5. Toque em **Ligar** para iniciar a monitorização. O ecrã permanece ativo enquanto a ligação estiver aberta.

## Compilar a partir do código-fonte

O projeto inclui o script [`build.ps1`](build.ps1) para compilar e assinar o APK diretamente com as ferramentas do Android SDK (sem Gradle):

### Pré-requisitos de compilação

- JDK 17+ (`javac` e `keytool`)
- Android SDK com `build-tools\36.0.0` e `platforms\android-36\android.jar` (via `ANDROID_HOME` ou `%LOCALAPPDATA%\Android\Sdk`)

### Gerar o APK

```powershell
powershell -ExecutionPolicy Bypass -File build.ps1
```

O APK assinado (chave de depuração gerada automaticamente em `build-keys\debug.keystore`) será criado em `build\TyreMon.apk`.

### Compilar e instalar via ADB

```powershell
powershell -ExecutionPolicy Bypass -File build.ps1 -Install
```

## Estrutura do projeto

```text
├── AndroidManifest.xml           # Manifesto e permissões Bluetooth
├── build.ps1                     # Script de compilação e empacotamento do APK
├── res/                          # Recursos Android (ícone e strings)
└── src/
    ├── core/pt/tyremon/obd/      # Lógica OBD/ELM327, ISO-TP, descodificador TPMS e política de leitura
    └── android/pt/tyremon/       # Interface Android (MainActivity, TyreView, ConsoleActivity) e Bluetooth
```

## Aviso de segurança

Esta aplicação efetua apenas operações de leitura junto da centralina e destina-se a fins informativos. Não substitui a verificação manual periódica da pressão dos pneus nem o sistema de aviso original do veículo. Não opere o telemóvel durante a condução.

## Licença

Esta aplicação é **totalmente gratuita para usar, estudar, modificar e partilhar**.
