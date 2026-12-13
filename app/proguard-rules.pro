# Règles de réduction du code (R8). Vide pour l'instant : les bibliothèques fournissent les leurs.

# Partage réseau SMB (smbj) : ses dépendances citent des classes de Java serveur absentes d'Android
# (expressions EL de mbassy, Kerberos GSS) qui ne servent pas à TITI.
-dontwarn javax.el.**
-dontwarn org.ietf.jgss.**
-dontwarn org.slf4j.**
# smbj et BouncyCastle chargent des classes par leur nom (fournisseurs de chiffrement) : gardées entières.
-keep class com.hierynomus.** { *; }
-keep class org.bouncycastle.** { *; }
-keep class net.engio.mbassy.** { *; }
