import { Card, Descriptions, Button, Space, Tag } from 'antd';
import type { GameSummary, InspectResult, PublishResult } from '../../services/api';
import type { StudioStep } from './StepNavigator';

interface PublishSidebarProps {
  step: StudioStep;
  inspectResult: InspectResult | null;
  publishResult: PublishResult | null;
  selectedGame: GameSummary | null;
  selectedForceUpdate: boolean;
  canPublish: boolean;
  onPublish: () => void;
  publishing: boolean;
}

const formatBytes = (bytes: number) => {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
};

/**
 * 右侧 sticky 发布摘要侧栏。
 * 持续展示当前最重要信息：文件名、包状态、版本、目标游戏、强更状态、发布按钮。
 */
export default function PublishSidebar({
  step,
  inspectResult,
  publishResult,
  selectedGame,
  selectedForceUpdate,
  canPublish,
  onPublish,
  publishing,
}: PublishSidebarProps) {
  const statusLabels: Record<StudioStep, { text: string; color: string }> = {
    upload: { text: '等待上传', color: 'default' },
    inspect: { text: '已识别', color: 'processing' },
    publish: { text: '已发布', color: 'success' },
  };

  const status = statusLabels[step];

  return (
    <Card
      title="发布摘要"
      className="publish-sidebar"
      style={{ borderRadius: 16 }}
    >
      <Space direction="vertical" style={{ width: '100%' }} size="middle">
        {inspectResult && (
          <Descriptions column={1} size="small">
            <Descriptions.Item label="文件名">
              {inspectResult.fileName}
            </Descriptions.Item>
            <Descriptions.Item label="包状态">
              <Tag color={status.color}>{status.text}</Tag>
            </Descriptions.Item>
            <Descriptions.Item label="版本号">
              {inspectResult.manifest.version}
            </Descriptions.Item>
            <Descriptions.Item label="目标游戏">
              {selectedGame?.name || '未选择'}
            </Descriptions.Item>
            <Descriptions.Item label="包内声明名">
              {inspectResult.manifest.name}
            </Descriptions.Item>
            <Descriptions.Item label="文件大小">
              {formatBytes(inspectResult.sizeBytes)}
            </Descriptions.Item>
            <Descriptions.Item label="强制更新">
              {selectedForceUpdate ? '是' : '否'}
            </Descriptions.Item>
          </Descriptions>
        )}

        {!inspectResult && step === 'upload' && (
          <div style={{ color: '#8c8c8c', textAlign: 'center', padding: '12px 0' }}>
            上传 zip 包后可查看摘要
          </div>
        )}

        {publishResult && (
          <Descriptions column={1} size="small">
            <Descriptions.Item label="强制更新">
              {selectedForceUpdate ? '是' : '否'}
            </Descriptions.Item>
            <Descriptions.Item label="发布结果">
              <Tag color="success">{publishResult.status}</Tag>
            </Descriptions.Item>
          </Descriptions>
        )}

        <Button
          type="primary"
          size="large"
          block
          disabled={!canPublish}
          loading={publishing}
          onClick={onPublish}
        >
          {publishing ? '发布中...' : '确认发布'}
        </Button>
      </Space>
    </Card>
  );
}
