# ARCHITECTURE.md — AI Companion Mod

Tek modül Fabric modu; MC 1.21.1 kaynakları resmî **Mojang mappings** ile yazılır.
`CompanionPlayer` bir **orkestra şefidir**: içinde iş mantığı yoktur,
yalnızca `CompanionModule` zincirini sırayla çalıştırır. Modüller birbirini doğrudan çağırmaz;
çakışmaları önlemek için `CompanionBlackboard` üzerinden haberleşir.

## Paket Yapısı
```
com.povrax.aicompanion
├── AiCompanionMod.java          # komut, JOIN senkronizasyonu ve tick olayları
├── core
│   ├── CompanionPlayer.java     # ServerPlayer alt sınıfı + pipeline conductor
│   ├── CompanionModule.java     # modül arayüzü: tick(blackboard, player)
│   ├── CompanionBlackboard.java # ortak durum (busyWithCombat, state, hedef, ...)
│   ├── CompanionManager.java    # isim/UUID kaydı ve AI pipeline
│   ├── CompanionLifeCycle.java # hasar/ölüm durumu ve kesin server-tick kaldırımı
│   └── CompanionPersistentState.java # companion-only stats/advancements
├── spawn
│   ├── CompanionSpawner.java    # async spawn, profil senkronizasyonu ve yaşam döngüsü
│   ├── CompanionNetwork.java    # private no-socket connection ve packet-discarding listener
│   └── CompanionSkin.java       # Mojang profil/texture lookup
├── navigation
│   └── FollowModule.java        # pasif takip (vanilla player tick/travel)
├── command
│   └── CompanionCommand.java    # /companion spawn <isim>
└── mixin
    └── PlayerListMixin.java     # global PlayerList stats/advancement kayıtlarını atlar
```

## Sınıf Sorumlulukları (1 satır)
- **AiCompanionMod** — komutu, gerçek oyuncunun JOIN profil senkronizasyonunu ve tick hook'larını kaydeder.
- **CompanionModule** — `tick(blackboard, player)` sözleşmesi; her modül tek yetenek.
- **CompanionBlackboard** — Modüller arası paylaşılan durum (busyWithCombat, state, target, followRange…).
- **CompanionManager** — Companion'ları isim/UUID ile tutar ve AI pipeline'ını çalıştırır.
- **CompanionLifeCycle** — Hasar işaretini, ölüm kilidini ve 20 server-tick'lik kaldırım zamanlamasını yönetir.
- **CompanionPlayer** — `ServerPlayer` alt sınıfı; her AI tick'inde modülleri sırayla çağırır.
- **CompanionPersistentState** — Companion için kalıcı dosya yazmayan stats/advancement nesneleri üretir.
- **PlayerListMixin** — Yalnızca `CompanionPlayer` için global stats/advancement map kayıtlarını atlar; gerçek oyuncularda vanilla davranışı değişmez.
- **CompanionSpawner** — Async spawn'ı, profil senkronizasyonunu, blok çarpışmasını ve cleanup'i orchestrate eder.
- **CompanionNetwork** — Private no-socket connection ve companion'a adreslenen paketleri discard eden listener'ı yönetir.
- **CompanionSkin** — Bağımsız UUID profili ve best-effort Mojang texture kopyasını hazırlar.
- **FollowModule** — Hedef oyuncuyu vanilla player tick/`travel()` ile takip eder; `busyWithCombat` durumunda durur.
- **CompanionCommand** — `/companion spawn <isim>` komutu (async skin entegrasyonu).

## Önemli Tasarım Kararları
- Companion global **`PlayerList.players` / `playersByUUID`'a eklenmez**. `ServerLevel.addNewPlayer(...)`
  entity manager, chunk tracking ve level player collection'ını kullanır; gerçek oyuncu oturumu oluşturmaz.
- `ServerPlayer` süper constructor'ı stats ve advancements için `PlayerList` çağırır. Bu iki metoda
  `PlayerListMixin` HEAD enjeksiyonu yapılır; companion için global private map'lere yazılmaz.
  `CompanionPersistentState` boş bir `ServerAdvancementManager` ve companion-specific, hiçbir zaman
  oluşturulmayan dosya yolları kullanır; stats/advancement save, award/revoke ve flush işlemlerini devre dışı bırakır.
  Sonradan yapılan lookup'lar `ServerPlayer.getStats()/getAdvancements()` ile aynı nesneleri döndürür.
- Spawn sırası: mevcut gerçek viewer'lara `ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(...)`
  → `ServerLevel.addNewPlayer(...)` → `CompanionManager.register(...)`.
- Companion'ın private `DiscardConnection` ve `CompanionPacketListener` sınıfları yalnızca public
  vanilla metotlarını override eder. Netty channel'a, private alanlara veya Forge-only `channel()`
  accessor'ına erişilmez; companion'a adreslenen paketler discard edilir.
- Tick ayrımı bytecode ile doğrulandı: `Player.isAlwaysTicking()` true olduğu için level entity callback'leri
  `ServerPlayer.tick()` çağırır. `END_SERVER_TICK` hook'unda private listener ayrıca `doTick()` çağırır;
  ardından AI pipeline çalışır. Gerçek oyuncunun keep-alive ve movement anti-cheat'i çalıştırılmaz.
- `ServerPlayConnectionEvents.JOIN`, Fabric API source ve vanilla `placeNewPlayer` sırası incelendiğinde
  player-abilities paketi construction sırasında, global/level player registration'dan önce çalışır.
  Hook yalnızca joining player'a canlı companion PlayerInfo paketleri gönderir.
- `CompanionLifeCycle` ölüm anında public `MinecraftServer.getTickCount()` değerini kaydeder.
  `END_SERVER_TICK` hook'u `CompanionSpawner.serverTick` üzerinden her tick'te bir kez çağrı yapar;
  20 tam server tick sonra entity `removePlayerImmediately(..., DISCARDED)` ile silinir. Vanilla
  `LivingEntity.tickDeath()` bu `ServerPlayer` subclass'ında reliable bir hook değildir; explicit path kullanılır.
- Aynı cleanup path'i advancement listener'larını kapatır, `ClientboundPlayerInfoRemovePacket` gönderir
  ve manager kaydını identity-safe şekilde temizler; removed/disconnected companion'lar da temizlenir.
- `SERVER_STOPPING` hook'u dünyalar hâlâ varken aynı cleanup path'ini tüm companion'lara uygular;
  böylece integrated-server restart'ında registry'de companion kalmaz.
- Spawn sırasında private listener kurulduktan sonra vanilla'nın `initInventoryMenu()` çağrısı da
  container listener/synchronizer bağlantısını kurmak için uygulanır.
- Companion global `PlayerList`te olmadığı için vanilla'nın chunk-sender drain'i ona işlemez;
  listener tick'inde mevcut `ChunkTrackingView` içindeki pending chunk'lar `dropChunk` ile
  discard edilir. Client batch/ack sahtekarlığı veya reflection kullanılmaz.
- Bağımsız random UUID zorunludur. Kopyalanan signed texture'ların bu UUID ile klient tarafından
  kabul edileceği iddia edilmez; skin rendering in-game test gerektirir.
- Async skin lookup'ından sonra owner'ın hâlâ canlı olduğu ve ismin hâlâ serbest olduğu yeniden kontrol edilir.
- Follow yaw'ı vanilla `Entity.calculateViewVector` ile eşleşir: yatay forward `(-sin(yaw), cos(yaw))`,
  hedefe bakış `atan2(-dx, dz)`; pitch `-atan2(dy, horizontalDistance)`.

## Doğrulama Durumu
- Resmî 1.21.1 server JAR ve Mojang mappings SHA-1 değerleri doğrulandı; ilgili sınıfların bytecode'u incelendi.
- Düzeltilmiş mapping/remapper 6.148 sınıfı hatasız işledi. ECJ 3.39.0/Java 21 kaynak kontrolü,
  tüm mod kaynakları + compile-only Fabric/Mixin stubs ile exit 0 ve hiçbir diagnostic üretmeden geçti.
  Bu gerçek Fabric/Gradle build veya runtime testi değildir; named server ve bundled library classpath'i kullanıldı.
- Loom 1.7 source'ü `useLegacyMixinAp = true` + `defaultRefmapName` gereksinimini doğruladı;
  `aicompanion.mixins.json` ve `fabric.mod.json` mixin config'i içerir.
- PR #2 GitHub Actions run `52156080216`, Java 21 + Gradle 8.10.2 ile gerçek Fabric/Loom build'i ve mod JAR
  upload'ını başarılı tamamladı; artifact adı `aicompanion-mod`. Yerel artifact indirme sandbox'ın Azure storage
  redirect'inde TLS EOF verdi; in-game test hâlâ bekleniyor.
- In-game kontrol listesi: mixin application/refmap, spawn sırasında null-channel/queue hatası,
  takip ve inventory tick'i, late join, ölüm/removal cleanup ve copied skin rendering.
