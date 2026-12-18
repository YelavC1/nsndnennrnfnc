.class public abstract Lorg/telegram/messenger/BuildVars;
.super Ljava/lang/Object;

# static fields
.field public static APP_ID:I = 0x0
.field public static BUILD_VERSION_STRING:Ljava/lang/String; = null
.field public static CHECK_UPDATES:Z = true

# direct methods
.method static constructor <clinit>()V
    .locals 1
    const-string v0, "13.4.6-beta11"
    sput-object v0, Lorg/telegram/messenger/BuildVars;->BUILD_VERSION_STRING:Ljava/lang/String;
    return-void
.end method
