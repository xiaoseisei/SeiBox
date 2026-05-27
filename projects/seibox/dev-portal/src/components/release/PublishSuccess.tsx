import { Alert, Button, Card, Col, Result, Row, Statistic } from 'antd';
import type { PublishResult } from '../../services/api';

interface PublishSuccessProps {
  result: PublishResult;
  gameName?: string;
  forceUpdate?: boolean;
  onViewVersions: () => void;
  onPublishAnother: () => void;
}

export default function PublishSuccess({
  result,
  gameName,
  forceUpdate = false,
  onViewVersions,
  onPublishAnother,
}: PublishSuccessProps) {
  const formatBytes = (bytes: number) => {
    if (bytes < 1024) return `${bytes} B`;
    if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
    return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  };

  return (
    <div>
      <Result
        status="success"
        title="Publish successful"
        subTitle={`${gameName || `Game ID: ${result.gameId}`} · Version ${result.version} is ready`}
        extra={[
          <Button type="primary" key="versions" onClick={onViewVersions}>
            View versions
          </Button>,
          <Button key="again" onClick={onPublishAnother}>
            Upload another version
          </Button>,
        ]}
      />

      <Alert
        type="success"
        showIcon
        style={{ borderRadius: 16, marginTop: 16 }}
        message="Client can see this game"
        description="This publish flow also marks the game as published, so the client home page can list it after refresh."
      />

      <Card style={{ borderRadius: 16, marginTop: 16 }}>
        <Row gutter={24}>
          <Col span={6}>
            <Statistic title="Target game" value={gameName || `#${result.gameId}`} />
          </Col>
          <Col span={6}>
            <Statistic title="Version" value={result.version} />
          </Col>
          <Col span={6}>
            <Statistic title="Package size" value={formatBytes(result.sizeBytes)} />
          </Col>
          <Col span={6}>
            <Statistic
              title="Publish mode"
              value={forceUpdate ? 'Force update' : 'Normal'}
              valueStyle={{ fontSize: 16 }}
            />
          </Col>
        </Row>
        <Row gutter={24} style={{ marginTop: 24 }}>
          <Col span={12}>
            <Statistic title="Version status" value={result.status === 'ready' ? 'ready' : result.status} />
          </Col>
          <Col span={12}>
            <Statistic
              title="SHA-256"
              value={result.sha256.slice(0, 12) + '...'}
              valueStyle={{ fontSize: 14 }}
            />
          </Col>
        </Row>
      </Card>
    </div>
  );
}
