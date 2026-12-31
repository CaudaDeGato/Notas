# Só remove o que não é usado. Os nomes ficam, para os erros continuarem legíveis e nada quebrar por busca de nome.
-dontobfuscate

# O ML Kit cria estas classes pelo nome. A regra que vem com ele guarda a classe, mas não o construtor, e sem o construtor o
# scanner fecha o app e nenhum texto de foto é lido. Só acontece no APK entregue, porque os testes não passam pela redução.
-keepclassmembers class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
