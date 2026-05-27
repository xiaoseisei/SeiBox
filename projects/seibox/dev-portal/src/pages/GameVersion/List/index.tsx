import { useEffect, useState } from 'react';
import { useParams, history } from 'umi';
import { Table, Tag, Button, Card, Typography, Space, Descriptions, Drawer, Modal, message, Alert } from 'antd';
import { ArrowLeftOutlined, CloudUploadOutlined, EyeOutlined, DeleteOutlined } from '@ant-design/icons';
import type { ColumnsType } from 'antd/es/table';
import { listVersions, deleteVersion, listGamesByStatus, type GameVersion, type GameSummary } from '../../../services/api';

const { Title, Text } = Typography;

const formatBytes = (bytes: number) => {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
};

const formatSha256 = (sha: string) =>
  sha.length > 16 ? `${sha.slice(0, 16)}...` : sha;

const summarizeErrorMessage = (message?: string | null) => {
  if (!message) return '-';
  return message.length > 36 ? `${message.slice(0, 36)}...` : message;
};

const compareSemver = (left: string, right: string) => {
  const leftParts = left.split('.').map((part) => Number(part) || 0);
  const rightParts = right.split('.').map((part) => Number(part) || 0);
  const length = Math.max(leftParts.length, rightParts.length);

  for (let index = 0; index < length; index += 1) {
    const diff = (leftParts[index] || 0) - (rightParts[index] || 0);
    if (diff !== 0) return diff;
  }

  return 0;
};

const statusColors: Record<string, string> = {
  ready: 'success',
  processing: 'processing',
  published: 'blue',
  failed: 'error',
};

const statusLabels: Record<string, string> = {
  ready: '就绪',
  processing: '处理中',
  published: '已发布',
  failed: '失败',
};

export default function GameVersionList() {
  const params = useParams<{ gameId: string }>();
  const gameId = Number(params.gameId) || 1;

  const [versions, setVersions] = useState<GameVersion[]>([]);
  const [loading, setLoading] = useState(true);
  const [deleting, setDeleting] = useState<string | null>(null);
  const [drawerVersion, setDrawerVersion] = useState<GameVersion | null>(null);
  const [gameInfo, setGameInfo] = useState<GameSummary | null>(null);

  useEffect(() => {
    loadVersions();
    loadGameInfo();
  }, [gameId]);

  const loadVersions = () => {
    setLoading(true);
    listVersions(gameId)
      .then(setVersions)
      .catch(() => setVersions([]))
      .finally(() => setLoading(false));
  };

  const loadGameInfo = () => {
    listGamesByStatus('all')
      .then((games) => {
        const matched = games.find((game) => game.id === gameId) ?? null;
        setGameInfo(matched);
      })
      .catch(() => setGameInfo(null));
  };

  const handleDelete = (record: GameVersion) => {
    Modal.confirm({
      title: `确认删除版本 ${record.version}？`,
      content: `版本 "${record.manifestName || record.version}"（v${record.version}）将被永久删除，此操作不可撤销。`,
      okText: '确认删除',
      okType: 'danger',
      cancelText: '取消',
      onOk: async () => {
        setDeleting(record.version);
        try {
          await deleteVersion(gameId, record.version);
          message.success(`版本 ${record.version} 已删除`);
          loadVersions();
        } catch (e) {
          message.error(e instanceof Error ? e.message : '删除失败');
        } finally {
          setDeleting(null);
        }
      },
    });
  };

  const columns: ColumnsType<GameVersion> = [
    {
      title: '版本号',
      dataIndex: 'version',
      key: 'version',
      sorter: (a, b) => compareSemver(a.version, b.version),
    },
    {
      title: '游戏名称',
      dataIndex: 'manifestName',
      key: 'manifestName',
      render: (name: string) => name || '-',
    },
    {
      title: '入口文件',
      dataIndex: 'entry',
      key: 'entry',
      render: (entry: string) => (
        <code style={{ fontSize: 12 }}>{entry || '-'}</code>
      ),
    },
    {
      title: '文件大小',
      dataIndex: 'fileSizeBytes',
      key: 'fileSizeBytes',
      render: (size: number) => formatBytes(size),
      sorter: (a, b) => a.fileSizeBytes - b.fileSizeBytes,
    },
    {
      title: '资源数',
      dataIndex: 'assetCount',
      key: 'assetCount',
      render: (count: number) => count ?? '-',
    },
    {
      title: 'SHA-256',
      dataIndex: 'sha256',
      key: 'sha256',
      render: (sha: string) => <code>{formatSha256(sha)}</code>,
    },
    {
      title: '状态',
      dataIndex: 'status',
      key: 'status',
      render: (status: string) => (
        <Space direction="vertical" size={4}>
          <Tag color={statusColors[status] || 'default'} style={{ marginRight: 0 }}>
            {statusLabels[status] || status}
          </Tag>
          {status === 'failed' && <Text type="danger">发布失败</Text>}
        </Space>
      ),
    },
    {
      title: '错误信息',
      key: 'errorMessage',
      render: (_, record) => (
        record.status === 'failed' ? (
          <Text type="danger" style={{ maxWidth: 220, display: 'inline-block' }}>
            {summarizeErrorMessage(record.errorMessage)}
          </Text>
        ) : (
          <Text type="secondary">-</Text>
        )
      ),
    },
    {
      title: '强制更新',
      dataIndex: 'forceUpdate',
      key: 'forceUpdate',
      render: (force: boolean) =>
        force ? <Tag color="error">是</Tag> : <Tag>否</Tag>,
    },
    {
      title: '发布时间',
      dataIndex: 'createdAt',
      key: 'createdAt',
      render: (t: string) => (t ? new Date(t).toLocaleString('zh-CN') : '-'),
      sorter: (a, b) =>
        new Date(a.createdAt).getTime() - new Date(b.createdAt).getTime(),
      defaultSortOrder: 'descend',
    },
    {
      title: '操作',
      key: 'action',
      render: (_, record) => (
        <Space>
          <Button
            type="link"
            size="small"
            icon={<EyeOutlined />}
            onClick={() => setDrawerVersion(record)}
          >
            详情
          </Button>
          <Button
            type="link"
            size="small"
            danger
            icon={<DeleteOutlined />}
            loading={deleting === record.version}
            onClick={() => handleDelete(record)}
          >
            删除
          </Button>
        </Space>
      ),
    },
  ];

  return (
    <div>
      <div style={{ marginBottom: 24 }}>
        <Space>
          <Button
            icon={<ArrowLeftOutlined />}
            onClick={() => history.push('/release-studio')}
          >
            返回发布台
          </Button>
          <Button
            type="primary"
            icon={<CloudUploadOutlined />}
            onClick={() => history.push('/release-studio')}
          >
            上传新版本
          </Button>
        </Space>
        <div style={{ marginTop: 12 }}>
          <Space size="small">
            <Text type="secondary">当前游戏状态</Text>
            <Tag color={statusColors[gameInfo?.status || ''] || 'default'}>
              {gameInfo?.status ? (statusLabels[gameInfo.status] || gameInfo.status) : '未知'}
            </Tag>
            {gameInfo?.latestVersion && (
              <Text type="secondary">最新可见版本：{gameInfo.latestVersion}</Text>
            )}
          </Space>
        </div>
      </div>

      <Card style={{ borderRadius: 16 }}>
        <Title level={4} style={{ marginTop: 0 }}>
          版本列表
          {!loading && (
            <Text type="secondary" style={{ fontSize: 14, marginLeft: 8 }}>
              共 {versions.length} 个版本
            </Text>
          )}
        </Title>

        <Table
          columns={columns}
          dataSource={versions}
          rowKey="id"
          loading={loading}
          pagination={{ pageSize: 10, showSizeChanger: true }}
          style={{ borderRadius: 16 }}
          rowClassName={(record) =>
            record.status === 'failed' ? 'version-row-failed' : ''
          }
        />
      </Card>

      <Drawer
        title="版本详情"
        placement="right"
        width={480}
        open={!!drawerVersion}
        onClose={() => setDrawerVersion(null)}
      >
        {drawerVersion && (
          <Descriptions column={1} bordered size="small">
            {drawerVersion.status === 'failed' && (
              <Descriptions.Item label="失败概览">
                <Alert
                  type="error"
                  showIcon
                  message={drawerVersion.errorMessage || '发布失败'}
                  description={
                    drawerVersion.errorCode
                      ? `错误码：${drawerVersion.errorCode}`
                      : '未返回错误码'
                  }
                />
              </Descriptions.Item>
            )}
            <Descriptions.Item label="ID">{drawerVersion.id}</Descriptions.Item>
            <Descriptions.Item label="游戏 ID">{drawerVersion.gameId}</Descriptions.Item>
            <Descriptions.Item label="版本号">{drawerVersion.version}</Descriptions.Item>
            <Descriptions.Item label="游戏名称">
              {drawerVersion.manifestName || '-'}
            </Descriptions.Item>
            <Descriptions.Item label="入口文件">
              {drawerVersion.entry || '-'}
            </Descriptions.Item>
            <Descriptions.Item label="资源数量">
              {drawerVersion.assetCount ?? '-'}
            </Descriptions.Item>
            <Descriptions.Item label="文件大小">
              {formatBytes(drawerVersion.fileSizeBytes)}
            </Descriptions.Item>
            <Descriptions.Item label="SHA-256">
              <code style={{ fontSize: 12, wordBreak: 'break-all' }}>
                {drawerVersion.sha256}
              </code>
            </Descriptions.Item>
            <Descriptions.Item label="更新日志">
              {drawerVersion.changelog || '-'}
            </Descriptions.Item>
            <Descriptions.Item label="强制更新">
              {drawerVersion.forceUpdate ? '是' : '否'}
            </Descriptions.Item>
            <Descriptions.Item label="状态">
              <Space direction="vertical" size={4}>
                <Tag color={statusColors[drawerVersion.status] || 'default'}>
                  {statusLabels[drawerVersion.status] || drawerVersion.status}
                </Tag>
                {drawerVersion.status === 'failed' && (
                  <Text type="danger">已记录失败信息，可直接定位问题</Text>
                )}
              </Space>
            </Descriptions.Item>
            {drawerVersion.status === 'failed' && (
              <>
                <Descriptions.Item label="错误码">
                  {drawerVersion.errorCode || '-'}
                </Descriptions.Item>
                <Descriptions.Item label="错误信息">
                  <span style={{ color: '#cf1322', fontWeight: 600 }}>
                    {drawerVersion.errorMessage || '-'}
                  </span>
                </Descriptions.Item>
                <Descriptions.Item label="失败时间">
                  {drawerVersion.failedAt
                    ? new Date(drawerVersion.failedAt).toLocaleString('zh-CN')
                    : '-'}
                </Descriptions.Item>
              </>
            )}
            <Descriptions.Item label="发布时间">
              {drawerVersion.createdAt
                ? new Date(drawerVersion.createdAt).toLocaleString('zh-CN')
                : '-'}
            </Descriptions.Item>
          </Descriptions>
        )}
      </Drawer>
    </div>
  );
}
