import { ensureActiveSession } from "../../services/auth-guard";

Page({
  onShow() {
    if (!ensureActiveSession()) {
      return;
    }
  },
});
