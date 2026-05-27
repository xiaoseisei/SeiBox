import { useEffect, useState } from 'react';
import { history } from 'umi';
import {
  Card,
  Row,
  Col,
  Statistic,
  Button,
  List,
  Typography,
  Tag,
  Space,
  Modal,
  Form,
  Input,
  Select,
  message,
} from 'antd';
import {
  CloudUploadOutlined,
  AppstoreOutlined,
  FileProtectOutlined,
  RightOutlined,
  PlusOutlined,
} from '@ant-design/icons';
import {
  createGame,
  listGames,
  listVersions,
  type CreateGamePayload,
  type GameSummary,
  type GameVersion,
} from '../../services/api';

const { Title, Text } = Typography;

const formatBytes = (bytes: number) => {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
};

export default function DashboardPage() {
  const [createForm] = Form.useForm<CreateGamePayload>();
  const [games, setGames] = useState<GameSummary[]>([]);
  const [recentVersions, setRecentVersions] = useState<GameVersion[]>([]);
  const [loading, setLoading] = useState(true);
  const [createModalOpen, setCreateModalOpen] = useState(false);
  const [creating, setCreating] = useState(false);

  useEffect(() => {
    void loadDashboardData();
  }, []);

  const loadDashboardData = async () => {
    setLoading(true);
    try {
      const gameList = await listGames().catch(() => [] as GameSummary[]);
      setGames(gameList);

      const firstGameId = gameList[0]?.id;
      if (!firstGameId) {
        setRecentVersions([]);
        return;
      }

      const versions = await listVersions(firstGameId).catch(() => [] as GameVersion[]);
      setRecentVersions(versions.slice(0, 5));
    } catch {
      setGames([]);
      setRecentVersions([]);
    } finally {
      setLoading(false);
    }
  };

  const totalInstallCount = games.reduce(
    (sum, g) => sum + g.installCount,
    0,
  );
  const firstGameId = games[0]?.id;

  const handleOpenCreateModal = () => {
    createForm.setFieldsValue({
      name: '',
      description: '',
      category: 'casual',
      iconUrl: '',
    });
    setCreateModalOpen(true);
  };

  const handleCreateGame = async () => {
    try {
      const values = await createForm.validateFields();
      setCreating(true);

      const created = await createGame({
        name: values.name.trim(),
        description: values.description?.trim() ?? '',
        category: values.category,
        iconUrl: values.iconUrl?.trim() ?? '',
      });

      message.success(`游戏「${created.name}」创建成功`);
      setCreateModalOpen(false);
      await loadDashboardData();
      history.push(`/release-studio?gameId=${created.id}`);
    } catch (error) {
      if (error instanceof Error) {
        message.error(error.message);
      }
    } finally {
      setCreating(false);
    }
  };

  return (
    <div>
      <div style={{ marginBottom: 24 }}>
        <Title level={3} style={{ margin: 0 }}>
          工作台
        </Title>
        <Text type="secondary">管理你的游戏与版本发布</Text>
      </div>

      {/* 统计卡片 */}
      <Row gutter={[16, 16]} style={{ marginBottom: 24 }}>
        <Col xs={24} sm={8}>
          <Card style={{ borderRadius: 16 }}>
            <Statistic
              title="游戏总数"
              value={games.length}
              prefix={<AppstoreOutlined />}
            />
          </Card>
        </Col>
        <Col xs={24} sm={8}>
          <Card style={{ borderRadius: 16 }}>
            <Statistic
              title="总安装量"
              value={totalInstallCount}
              prefix={<FileProtectOutlined />}
            />
          </Card>
        </Col>
        <Col xs={24} sm={8}>
          <Card style={{ borderRadius: 16 }}>
            <Statistic
              title="最新版本"
              value={games.filter((g) => g.latestVersion).length}
              suffix={`/ ${games.length}`}
              prefix={<CloudUploadOutlined />}
            />
          </Card>
        </Col>
      </Row>

      <Row gutter={[16, 16]}>
        {/* 快速入口 */}
        <Col xs={24} md={12}>
          <Card
            title="快速操作"
            style={{ borderRadius: 16 }}
          >
            <Space direction="vertical" style={{ width: '100%' }} size="middle">
              <Button
                size="large"
                block
                icon={<PlusOutlined />}
                onClick={handleOpenCreateModal}
              >
                新增游戏
              </Button>
              <Button
                type="primary"
                size="large"
                block
                icon={<CloudUploadOutlined />}
                onClick={() => history.push('/release-studio')}
              >
                智能上传发布台
              </Button>
              <Button
                block
                icon={<AppstoreOutlined />}
                onClick={() => history.push('/games')}
              >
                我的游戏
              </Button>
              <Button
                block
                icon={<AppstoreOutlined />}
                onClick={() => {
                  if (firstGameId) {
                    history.push(`/games/${firstGameId}/versions`);
                  }
                }}
                disabled={!firstGameId}
              >
                查看版本列表
              </Button>
            </Space>
          </Card>
        </Col>

        {/* 最近发布 */}
        <Col xs={24} md={12}>
          <Card
            title="最近发布"
            style={{ borderRadius: 16 }}
            loading={loading}
          >
            {recentVersions.length === 0 ? (
              <div style={{ color: '#8c8c8c', textAlign: 'center', padding: '24px 0' }}>
                暂无发布记录
              </div>
            ) : (
              <List
                size="small"
                dataSource={recentVersions}
                renderItem={(v) => (
                  <List.Item
                    actions={[
                      <Button
                        type="link"
                        size="small"
                        onClick={() => history.push(`/games/${v.gameId}/versions`)}
                      >
                        <RightOutlined />
                      </Button>,
                    ]}
                  >
                    <List.Item.Meta
                      title={
                        <Space>
                          <span>{v.manifestName || `版本 ${v.version}`}</span>
                          <Tag
                            color={v.status === 'ready' ? 'success' : 'default'}
                            style={{ fontSize: 11 }}
                          >
                            {v.status}
                          </Tag>
                        </Space>
                      }
                      description={
                        <Text type="secondary" style={{ fontSize: 12 }}>
                          v{v.version} · {formatBytes(v.fileSizeBytes)} ·{' '}
                          {v.createdAt
                            ? new Date(v.createdAt).toLocaleDateString('zh-CN')
                            : '-'}
                        </Text>
                      }
                    />
                  </List.Item>
                )}
              />
            )}
          </Card>
        </Col>
      </Row>

      <Modal
        title="新增游戏"
        open={createModalOpen}
        onCancel={() => setCreateModalOpen(false)}
        onOk={handleCreateGame}
        confirmLoading={creating}
        okText="创建并前往发布台"
        cancelText="取消"
        destroyOnHidden
      >
        <Form
          form={createForm}
          layout="vertical"
          initialValues={{
            category: 'casual',
          }}
        >
          <Form.Item
            name="name"
            label="游戏名称"
            rules={[{ required: true, message: '请输入游戏名称' }]}
          >
            <Input placeholder="例如：像素冒险" maxLength={64} />
          </Form.Item>
          <Form.Item name="description" label="游戏描述">
            <Input.TextArea
              rows={3}
              placeholder="简要描述游戏玩法、题材或主要特色"
              maxLength={500}
            />
          </Form.Item>
          <Form.Item
            name="category"
            label="分类"
            rules={[{ required: true, message: '请选择游戏分类' }]}
          >
            <Select
              options={[
                { label: '休闲', value: 'casual' },
                { label: '动作', value: 'action' },
                { label: '冒险', value: 'adventure' },
                { label: '益智', value: 'puzzle' },
                { label: '策略', value: 'strategy' },
                { label: '角色扮演', value: 'rpg' },
              ]}
            />
          </Form.Item>
          <Form.Item name="iconUrl" label="图标地址">
            <Input placeholder="可选，例如：/h5/demo/icon.png 或 https://..." />
          </Form.Item>
        </Form>
      </Modal>
    </div>
  );
}
