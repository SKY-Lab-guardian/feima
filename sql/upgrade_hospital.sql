-- 仅适用于 PR #1 的分钟排班库。请先备份并选中目标库，只执行一次。
ALTER TABLE doctor
  ADD COLUMN pwd_hash VARCHAR(160) DEFAULT NULL,
  ADD COLUMN active BOOLEAN NOT NULL DEFAULT TRUE;
