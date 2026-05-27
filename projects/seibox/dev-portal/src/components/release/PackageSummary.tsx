import { Descriptions, Tag, Card } from 'antd';
import type { InspectResult } from '../../services/api';

interface PackageSummaryProps {
  result: InspectResult;
}

/**
 * 自动识别结果展示卡片。
 * 使用 ProDescriptions 风格展示 manifest 摘要信息。
 */
export default function PackageSummary({ result }: PackageSummaryProps) {
  const { manifest } = result;

  const formatBytes = (bytes: number) => {
    if (bytes < 1024) return `${bytes} B`;
    if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
    return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  };

  const formatSha256 = (sha: string) =>
    sha.length > 16 ? `${sha.slice(0, 16)}...` : sha;

  return (
    <Card
      title={
        <span>
          自动识别结果
          <Tag color="success" style={{ marginLeft: 8 }}>
            识别成功
          </Tag>
        </span>
      }
      style={{ borderRadius: 16 }}
    >
      <Descriptions
        column={2}
        size="small"
        className="summary-grid"
      >
        <Descriptions.Item label="游戏名称">
          {manifest.name}
        </Descriptions.Item>
        <Descriptions.Item label="版本号">
          {manifest.version}
        </Descriptions.Item>
        <Descriptions.Item label="入口文件">
          {manifest.entry}
        </Descriptions.Item>
        <Descriptions.Item label="资源数量">
          {manifest.assets.length} 个文件
        </Descriptions.Item>
        <Descriptions.Item label="权限声明">
          {manifest.permissions?.length
            ? manifest.permissions.join(', ')
            : '无'}
        </Descriptions.Item>
        <Descriptions.Item label="窗口尺寸">
          {manifest.window
            ? `${manifest.window.width} × ${manifest.window.height}`
            : '未指定'}
        </Descriptions.Item>
        <Descriptions.Item label="文件大小">
          {formatBytes(result.sizeBytes)}
        </Descriptions.Item>
        <Descriptions.Item label="SHA-256">
          <code>{formatSha256(result.sha256)}</code>
        </Descriptions.Item>
      </Descriptions>
    </Card>
  );
}
