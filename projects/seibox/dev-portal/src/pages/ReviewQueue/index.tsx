import { useEffect, useMemo, useState } from 'react';
import { history } from 'umi';
import {
  Alert,
  Button,
  Card,
  Input,
  Modal,
  Space,
  Table,
  Tag,
  Typography,
  message,
} from 'antd';
import type { ColumnsType } from 'antd/es/table';
import {
  ArrowLeftOutlined,
  CheckOutlined,
  ReloadOutlined,
  StopOutlined,
} from '@ant-design/icons';
import {
  approveGame,
  listPendingReviewGames,
  rejectGame,
  type GameSummary,
} from '../../services/api';
import { getCurrentNickname } from '../../services/auth';

const { Title, Text, Paragraph } = Typography;

const statusColors: Record<string, string> = {
  draft: 'default',
  published: 'success',
  archived: 'warning',
};

const statusLabels: Record<string, string> = {
  draft: '草稿',
  published: '已发布',
  archived: '已归档',
};

const reviewStatusColors: Record<string, string> = {
  pending_review: 'orange',
  approved: 'green',
  rejected: 'red',
};

const reviewStatusLabels: Record<string, string> = {
  pending_review: '待审',
  approved: '已通过',
  rejected: '已驳回',
};

export default function ReviewQueuePage() {
  const [games, setGames] = useState<GameSummary[]>([]);
  const [loading, setLoading] = useState(true);
  const [busyId, setBusyId] = useState<number | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [rejectTarget, setRejectTarget] = useState<GameSummary | null>(null);
  const [rejectComment, setRejectComment] = useState('');

  const reviewerName = useMemo(() => getCurrentNickname() || 'admin', []);

  useEffect(() => {
    void loadQueue();
  }, []);

  const loadQueue = async () => {
    setLoading(true);
    setError(null);
    try {
      const items = await listPendingReviewGames();
      setGames(items);
    } catch (err) {
      setError(err instanceof Error ? err.message : '加载审核队列失败');
      setGames([]);
    } finally {
      setLoading(false);
    }
  };

  const handleApprove = (game: GameSummary) => {
    Modal.confirm({
      title: `通过「${game.name}」？`,
      content: '通过后该游戏会被标记为已通过，并进入已发布状态。',
      okText: '通过',
      cancelText: '取消',
      icon: <CheckOutlined />,
      onOk: async () => {
        setBusyId(game.id);
        try {
          await approveGame(game.id, reviewerName);
          message.success(`已通过「${game.name}」`);
          await loadQueue();
        } catch (err) {
          message.error(err instanceof Error ? err.message : '审核通过失败');
        } finally {
          setBusyId(null);
        }
      },
    });
  };

  const handleReject = async () => {
    if (!rejectTarget) return;

    const comment = rejectComment.trim();
    if (!comment) {
      message.warning('请填写驳回原因');
      return;
    }

    setBusyId(rejectTarget.id);
    try {
      await rejectGame(rejectTarget.id, comment, reviewerName);
      message.success(`已驳回「${rejectTarget.name}」`);
      setRejectTarget(null);
      setRejectComment('');
      await loadQueue();
    } catch (err) {
      message.error(err instanceof Error ? err.message : '驳回失败');
    } finally {
      setBusyId(null);
    }
  };

  const columns: ColumnsType<GameSummary> = [
    {
      title: '游戏',
      dataIndex: 'name',
      key: 'name',
      render: (name: string, record) => (
        <Space direction="vertical" size={2}>
          <Space wrap>
            <Text strong>{name}</Text>
            <Tag color={statusColors[record.status] || 'default'}>
              {statusLabels[record.status] || record.status}
            </Tag>
            <Tag color={reviewStatusColors[record.reviewStatus || ''] || 'orange'}>
              {reviewStatusLabels[record.reviewStatus || ''] || record.reviewStatus || '待审'}
            </Tag>
          </Space>
          <Text type="secondary">{record.description || '暂无描述'}</Text>
        </Space>
      ),
    },
    {
      title: '分类',
      dataIndex: 'category',
      key: 'category',
      render: (value: string) => value || '-',
    },
    {
      title: '最新版本',
      dataIndex: 'latestVersion',
      key: 'latestVersion',
      render: (value: string | null) => value || '-',
    },
    {
      title: '安装量',
      dataIndex: 'installCount',
      key: 'installCount',
    },
    {
      title: '审核意见',
      dataIndex: 'reviewComment',
      key: 'reviewComment',
      render: (value: string | null) => (
        <Paragraph style={{ marginBottom: 0, maxWidth: 240 }}>
          {value || '-'}
        </Paragraph>
      ),
    },
    {
      title: '操作',
      key: 'action',
      render: (_, record) => (
        <Space>
          <Button
            type="primary"
            icon={<CheckOutlined />}
            loading={busyId === record.id}
            onClick={() => handleApprove(record)}
          >
            通过
          </Button>
          <Button
            danger
            icon={<StopOutlined />}
            loading={busyId === record.id}
            onClick={() => {
              setRejectTarget(record);
              setRejectComment('');
            }}
          >
            驳回
          </Button>
        </Space>
      ),
    },
  ];

  return (
    <div>
      <div style={{ marginBottom: 24 }}>
        <Title level={3} style={{ margin: 0 }}>
          审核队列
        </Title>
        <Text type="secondary">
          管理员在这里查看所有待审游戏，并决定通过或驳回。
        </Text>
        <div style={{ marginTop: 8 }}>
          <Space wrap>
            <Button
              size="small"
              icon={<ArrowLeftOutlined />}
              onClick={() => history.push('/dashboard')}
            >
              返回工作台
            </Button>
            <Button
              size="small"
              icon={<ReloadOutlined />}
              onClick={() => void loadQueue()}
            >
              刷新
            </Button>
          </Space>
        </div>
      </div>

      {error ? (
        <Alert
          type="error"
          showIcon
          message="加载失败"
          description={error}
          style={{ marginBottom: 16 }}
        />
      ) : null}

      <Card style={{ borderRadius: 16 }} loading={loading}>
        <Table
          rowKey="id"
          columns={columns}
          dataSource={games}
          pagination={{ pageSize: 10, showSizeChanger: true }}
          locale={{ emptyText: '当前没有待审游戏' }}
        />
      </Card>

      <Modal
        title={rejectTarget ? `驳回「${rejectTarget.name}」` : '驳回审核'}
        open={!!rejectTarget}
        onCancel={() => {
          setRejectTarget(null);
          setRejectComment('');
        }}
        onOk={handleReject}
        okText="确认驳回"
        cancelText="取消"
        okButtonProps={{ danger: true }}
        destroyOnHidden
      >
        <Space direction="vertical" style={{ width: '100%' }} size="middle">
          <Alert
            type="warning"
            showIcon
            message="请输入驳回原因"
            description="驳回原因会同步给开发者，方便他们根据意见修改后重新提交。"
          />
          <Input.TextArea
            rows={5}
            value={rejectComment}
            onChange={(event) => setRejectComment(event.target.value)}
            placeholder="例如：入口文件缺失，或 manifest 中 entry 路径不正确"
            maxLength={500}
          />
        </Space>
      </Modal>
    </div>
  );
}
