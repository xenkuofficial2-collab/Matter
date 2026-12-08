.class public final Lcom/ryn/keyflaw/plugins/PuppetLayerLinkClick;
.super Ljava/lang/Object;
.source "PuppetLayerLinkClick.java"

# interfaces
.implements LAkmZSXMh;

.field private final model:LQjdSO9;

.method public constructor <init>(LQjdSO9;)V
    .locals 0
    invoke-direct {p0}, Ljava/lang/Object;-><init>()V
    iput-object p1, p0, Lcom/ryn/keyflaw/plugins/PuppetLayerLinkClick;->model:LQjdSO9;
    return-void
.end method

.method public final fzZ6OQ2f()Ljava/lang/Object;
    .locals 1
    iget-object v0, p0, Lcom/ryn/keyflaw/plugins/PuppetLayerLinkClick;->model:LQjdSO9;
    iget-object v0, v0, LQjdSO9;->fzZ6OQ2f:Ljava/lang/String;
    invoke-static {v0}, Lcom/ryn/keyflaw/plugins/PuppetLayerLinkBridge;->openFor(Ljava/lang/String;)V
    sget-object v0, LVwVEEfjrp;->fzZ6OQ2f:LVwVEEfjrp;
    return-object v0
.end method
